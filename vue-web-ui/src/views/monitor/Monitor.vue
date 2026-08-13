<script setup lang="ts">
/**
 * 服务器监控页（管理员·运维）：实时大盘（WebSocket）+ 历史曲线（ECharts）+ 告警列表。
 * - 实时数据经 /ws/monitor 推送（每 10s 一次快照），首次进入先拉 GET /servers 兜底
 * - 历史曲线按 1h/24h/7d + 指标选择降采样查询
 * - 告警 Tab 分页展示，未读角标 = 告警中数量
 */
import { computed, onMounted, ref, watch } from 'vue'
import { createDiscreteApi } from 'naive-ui'
import VChart from 'vue-echarts'
import { use } from 'echarts/core'
import { CanvasRenderer } from 'echarts/renderers'
import { LineChart } from 'echarts/charts'
import { GridComponent, TooltipComponent, LegendComponent } from 'echarts/components'
import type { EChartsOption } from 'echarts'
import { monitorApi, type MonitorSnapshot, type AlertVO, type AlertRuleVO, type AlertRuleDTO } from '@sca/api'
import { useWebSocket } from '@/hooks/useWebSocket'
import { useUserStore } from '@/store/user'
import { isDark } from '@/hooks/useTheme'
import { getToken } from '@sca/utils'

// 按需注册 ECharts 模块（避免全量引入）
use([CanvasRenderer, LineChart, GridComponent, TooltipComponent, LegendComponent])

/** 当前 Tab：realtime=实时大盘 history=历史曲线 alerts=告警 rules=告警规则 */
const activeTab = ref<'realtime' | 'history' | 'alerts' | 'rules'>('realtime')

const userStore = useUserStore()

/** 实时快照（WebSocket 推送更新） */
const snapshot = ref<MonitorSnapshot | null>(null)
/** 加载中 */
const loading = ref(true)

/** 使用率颜色：<60 绿 <85 黄 其余红 */
function usageColor(usage: number): 'success' | 'warning' | 'error' {
  if (usage < 60) {
    return 'success'
  }
  if (usage < 85) {
    return 'warning'
  }
  return 'error'
}

/** 字节数格式化（网络流量/内存/磁盘展示用） */
function formatBytes(bytes: number): string {
  if (bytes < 1024) {
    return bytes + ' B'
  }
  const units = ['KB', 'MB', 'GB', 'TB']
  let value = bytes
  let idx = -1
  do {
    value /= 1024
    idx += 1
  } while (value >= 1024 && idx < units.length - 1)
  return value.toFixed(1) + ' ' + units[idx]
}

// ============ 实时大盘 ============
/** 主机指标描述卡片 */
const hostCards = computed(() => {
  const h = snapshot.value?.host
  if (!h) {
    return []
  }
  return [
    { label: 'CPU 使用率', value: `${h.cpuUsage.toFixed(1)}%`, bar: h.cpuUsage, color: usageColor(h.cpuUsage) },
    { label: '内存使用率', value: `${h.memoryUsage.toFixed(1)}%`, bar: h.memoryUsage, color: usageColor(h.memoryUsage) },
    { label: '磁盘使用率', value: `${h.diskUsage.toFixed(1)}%`, bar: h.diskUsage, color: usageColor(h.diskUsage) },
    { label: '网络入/出', value: `${formatBytes(h.networkIn)}/s ↓ ${formatBytes(h.networkOut)}/s ↑`, ext: true },
    { label: '系统线程数', value: `${h.threadCount}`, ext: true },
    { label: '系统负载/核', value: `${h.systemLoad.toFixed(2)} / ${h.cpuCoreCount}核`, ext: true }
  ]
})

// ============ 历史曲线 ============
/** 可绘图指标 */
const metricOptions = [
  { value: 'cpu_usage', label: 'CPU 使用率 (%)' },
  { value: 'memory_usage', label: '内存使用率 (%)' },
  { value: 'disk_usage', label: '磁盘使用率 (%)' },
  { value: 'network_in', label: '网络入 (B/s)' },
  { value: 'network_out', label: '网络出 (B/s)' },
  { value: 'thread_count', label: '线程数' }
]
/** 时间范围 */
const rangeOptions = [
  { value: '1h', label: '1 小时' },
  { value: '24h', label: '24 小时' },
  { value: '7d', label: '7 天' }
]
/** 当前指标 */
const selectedMetric = ref('cpu_usage')
/** 当前范围 */
const selectedRange = ref<'1h' | '24h' | '7d'>('1h')
/** 曲线数据点 */
const points = ref<{ time: string; value: number }[]>([])
/** 曲线加载中 */
const chartLoading = ref(false)

/** ECharts 折线图配置 */
const chartOption = computed<EChartsOption>(() => ({
  tooltip: { trigger: 'axis' },
  legend: { show: false },
  grid: { left: 16, right: 16, top: 24, bottom: 24, containLabel: true },
  xAxis: { type: 'time' },
  yAxis: { type: 'value', scale: true },
  series: [
    {
      name: '指标',
      type: 'line',
      smooth: true,
      showSymbol: false,
      data: points.value.map((p) => [p.time, p.value]),
      lineStyle: { width: 2 },
      areaStyle: { opacity: 0.08 }
    }
  ]
}))

/** 加载历史曲线 */
async function loadHistory() {
  chartLoading.value = true
  try {
    points.value = await monitorApi.getMetrics(selectedRange.value, selectedMetric.value)
  } catch {
    points.value = []
  } finally {
    chartLoading.value = false
  }
}

// ============ 告警 ============
/** 告警列表 */
const alerts = ref<AlertVO[]>([])
/** 告警分页信息 */
const alertPage = ref({ page: 1, size: 10, total: 0 })
/** 告警中数量（未读角标） */
const activeCount = ref(0)
/** 告警加载中 */
const alertLoading = ref(false)
/** 告警 Tab 是否已加载过（懒加载标志：只置 true 一次，切换离开再切回不重复请求） */
const alertsLoaded = ref(false)

/** 告警级别文案 */
function levelLabel(level: number): string {
  return level === 2 ? '严重' : '警告'
}

/** 告警级别 tag 类型 */
function levelTagType(level: number): 'error' | 'warning' {
  return level === 2 ? 'error' : 'warning'
}

/** 指标 key → 中文标签（未定义时原样返回） */
function metricLabel(key: string): string {
  return metricOptions.find((o) => o.value === key)?.label ?? key
}

/** 加载告警列表（分页 + 告警中数量） */
async function loadAlerts() {
  alertLoading.value = true
  try {
    const result = await monitorApi.pageAlerts({ page: alertPage.value.page, size: alertPage.value.size })
    alerts.value = result.records
    alertPage.value.total = result.total
    const active = await monitorApi.pageAlerts({ page: 1, size: 1, status: 'ACTIVE' })
    activeCount.value = active.total
    // 仅成功后置位：失败时用户切走再切回可重新触发加载
    alertsLoaded.value = true
  } catch {
    alerts.value = []
  } finally {
    alertLoading.value = false
  }
}

/** 告警 Tab 懒加载：首次切到 alerts 才拉取，之后切回不再重复请求（翻页仍走 changePage） */
watch(() => activeTab.value, (tab) => { if (tab === 'alerts' && !alertsLoaded.value) { loadAlerts() } })

/** 翻页（clamp：页码下限 1，防非法值触发越界请求） */
function changePage(page: number) {
  alertPage.value.page = Math.max(1, page)
  loadAlerts()
}

// ============ 告警规则 ============
const { message, dialog } = createDiscreteApi(['message', 'dialog'])

/** 告警规则列表 */
const rules = ref<AlertRuleVO[]>([])
/** 规则加载中 */
const rulesLoading = ref(false)
/** 规则弹窗显隐 */
const showRuleModal = ref(false)
/** 当前编辑中的规则（null=新增） */
const editingRuleId = ref<string | null>(null)

/** 规则表单模型（新增/编辑共用；operator/level 放宽为表单控件值类型，提交时断言为契约类型） */
const ruleForm = ref<{
  ruleName: string
  metricKey: string
  operator: string
  threshold: number
  level: number
  enabled?: number
  remark?: string
}>({
  ruleName: '',
  metricKey: 'cpu_usage',
  operator: '>',
  threshold: 90,
  level: 1,
  enabled: 1,
  remark: ''
})

/** 表单模型 → 契约入参（operator/level 断言为 AlertRuleDTO 的字面量类型） */
function toRuleDTO(): AlertRuleDTO {
  return {
    ruleName: ruleForm.value.ruleName,
    metricKey: ruleForm.value.metricKey,
    operator: ruleForm.value.operator as AlertRuleDTO['operator'],
    threshold: ruleForm.value.threshold,
    level: ruleForm.value.level as 1 | 2,
    enabled: ruleForm.value.enabled,
    remark: ruleForm.value.remark
  }
}

/** 操作符选项 */
const operatorOptions = [
  { value: '>', label: '>' },
  { value: '>=', label: '>=' },
  { value: '<', label: '<' },
  { value: '<=', label: '<=' }
]

/** 加载告警规则列表 */
async function loadRules() {
  rulesLoading.value = true
  try {
    rules.value = await monitorApi.listAlertRules()
  } catch {
    rules.value = []
  } finally {
    rulesLoading.value = false
  }
}

/** 打开新增弹窗 */
function openCreate() {
  editingRuleId.value = null
  ruleForm.value = { ruleName: '', metricKey: 'cpu_usage', operator: '>', threshold: 90, level: 1, enabled: 1, remark: '' }
  showRuleModal.value = true
}

/** 打开编辑弹窗（回填规则数据） */
function openEdit(rule: AlertRuleVO) {
  editingRuleId.value = rule.id
  ruleForm.value = {
    ruleName: rule.ruleName,
    metricKey: rule.metricKey,
    operator: rule.operator,
    threshold: rule.threshold,
    level: rule.level,
    enabled: rule.enabled,
    remark: rule.remark
  }
  showRuleModal.value = true
}

/** 保存规则（新增或编辑），成功后关闭弹窗并刷新列表 */
async function saveRule() {
  if (!ruleForm.value.ruleName.trim()) {
    message.warning('请输入规则名称')
    return
  }
  if (editingRuleId.value) {
    await monitorApi.updateAlertRule(editingRuleId.value, toRuleDTO())
    message.success('规则已更新')
  } else {
    await monitorApi.createAlertRule(toRuleDTO())
    message.success('规则已创建')
  }
  showRuleModal.value = false
  loadRules()
}

/** 删除规则（确认后删除并刷新） */
function removeRule(rule: AlertRuleVO) {
  dialog.warning({
    title: '删除告警规则',
    content: `确定删除规则「${rule.ruleName}」吗？删除后不再按该规则检测告警。`,
    positiveText: '删除',
    negativeText: '取消',
    onPositiveClick: async () => {
      await monitorApi.deleteAlertRule(rule.id)
      message.success('规则已删除')
      loadRules()
    }
  })
}

/** 启停规则（切换 enabled 后保存） */
async function toggleRule(rule: AlertRuleVO) {
  const nextEnabled = rule.enabled === 1 ? 0 : 1
  const dto: AlertRuleDTO = {
    ruleName: rule.ruleName,
    metricKey: rule.metricKey,
    operator: rule.operator as AlertRuleDTO['operator'],
    threshold: rule.threshold,
    level: rule.level as AlertRuleDTO['level'],
    enabled: nextEnabled,
    remark: rule.remark
  }
  await monitorApi.updateAlertRule(rule.id, dto)
  message.success(nextEnabled === 1 ? '规则已启用' : '规则已停用')
  loadRules()
}

// ============ 初始化 ============
onMounted(async () => {
  // 先拉一次快照兜底，随后 WebSocket 持续推送刷新
  try {
    snapshot.value = await monitorApi.getSnapshot()
  } catch {
    snapshot.value = null
  } finally {
    loading.value = false
  }
  loadHistory()
  loadRules()

  // WebSocket 实时推送（方案 A query token，兼容网关 Sa-Token 读 query 转会话；组件卸载时自动关闭）
  const rawToken = userStore.token || getToken()
  const wsProtocol = window.location.protocol === 'https:' ? 'wss' : 'ws'
  const wsBaseUrl = `${wsProtocol}://${window.location.host}/ws/monitor`
  const wsUrl = rawToken
    ? `${wsBaseUrl}?token=${encodeURIComponent(rawToken)}`
    : wsBaseUrl
  useWebSocket({
    url: wsUrl,
    onMessage: (data) => {
      try {
        snapshot.value = JSON.parse(data) as MonitorSnapshot
      } catch {
        // 忽略非 JSON 心跳/异常消息
      }
    }
  })
})
</script>

<template>
  <div class="w-full">
    <div class="flex items-center justify-end mb-4">
      <!-- 未读告警角标 -->
      <n-badge :value="activeCount" :max="99" type="error" show-zero>
        <n-button size="small" @click="() => { activeTab = 'alerts'; loadAlerts() }">
          告警中 {{ activeCount }} 条
        </n-button>
      </n-badge>
    </div>

    <n-tabs v-model:value="activeTab" type="line">
      <!-- ============ Tab1 实时大盘 ============ -->
      <n-tab-pane name="realtime" tab="实时大盘">
        <n-spin :show="loading">
          <div v-if="snapshot" class="space-y-4">
            <!-- 主机指标卡片 -->
            <n-card :bordered="true">
              <div class="flex items-center justify-between mb-4">
                <n-text class="font-medium text-text1">
                  {{ snapshot.host?.hostName || '本机节点' }}
                </n-text>
                <n-tag size="small" round type="success">主机</n-tag>
              </div>
              <div class="grid grid-cols-2 md:grid-cols-3 gap-4">
                <div v-for="card in hostCards" :key="card.label">
                  <div class="flex justify-between text-xs text-text3 mb-1">
                    <span>{{ card.label }}</span>
                    <span>{{ card.value }}</span>
                  </div>
                  <n-progress
                    v-if="!card.ext"
                    type="line"
                    :percentage="card.bar as number"
                    :status="card.color"
                    :height="8"
                  />
                </div>
              </div>
            </n-card>

            <!-- 应用实例列表 -->
            <n-card :bordered="true">
              <n-text class="font-medium text-text1 block mb-3">微服务实例</n-text>
              <div v-if="snapshot.apps?.length" class="space-y-2">
                <div
                  v-for="app in snapshot.apps"
                  :key="app.serviceName + app.instanceId"
                  class="flex items-center justify-between border-b border-neutral-light pb-2"
                >
                  <div class="flex items-center gap-2 min-w-0">
                    <n-tag size="small" :type="app.status === 'UP' ? 'success' : 'error'" round>
                      {{ app.status }}
                    </n-tag>
                    <n-text class="text-body font-medium text-text2 truncate">
                      {{ app.serviceName }}
                    </n-text>
                    <n-text depth="3" class="text-xs truncate">{{ app.instanceId }}</n-text>
                  </div>
                  <div class="flex items-center gap-4 text-xs text-text3 shrink-0">
                    <span>堆 {{ app.jvmHeapMaxBytes ? ((app.jvmHeapUsedBytes / app.jvmHeapMaxBytes) * 100).toFixed(0) : '-' }}%</span>
                    <span>线程 {{ app.threadCount }}</span>
                    <span>HTTP {{ app.httpRequestsTotal }}</span>
                  </div>
                </div>
              </div>
              <n-empty v-else description="暂无应用实例数据" class="py-8" />
            </n-card>
          </div>
          <n-empty v-else-if="!loading" description="暂无监控数据（请确认后端监控服务已启动）" class="blank-page" />
        </n-spin>
      </n-tab-pane>

      <!-- ============ Tab2 历史曲线 ============ -->
      <n-tab-pane name="history" tab="历史曲线">
        <div class="flex flex-wrap items-center gap-3 mb-4">
          <n-select
            v-model:value="selectedMetric"
            :options="metricOptions"
            class="w-48"
            size="small"
            @update:value="loadHistory"
          />
          <n-radio-group v-model:value="selectedRange" size="small" @update:value="loadHistory">
            <n-radio-button v-for="opt in rangeOptions" :key="opt.value" :value="opt.value">
              {{ opt.label }}
            </n-radio-button>
          </n-radio-group>
        </div>
        <n-card :bordered="true" :content-style="{ padding: '16px' }">
          <n-spin :show="chartLoading">
            <VChart
              v-if="points.length"
              :option="chartOption"
              :theme="isDark ? 'dark' : undefined"
              class="h-72"
              autoresize
            />
            <!-- A-P2-02：卡片内空态 → blank-card（py-12 紧凑档） -->
            <n-empty v-else description="暂无历史数据（采样任务运行中）" class="blank-card" />
          </n-spin>
        </n-card>
      </n-tab-pane>

      <!-- ============ Tab3 告警 ============ -->
      <n-tab-pane name="alerts" tab="告警">
        <n-spin :show="alertLoading">
          <n-table :bordered="false" :single-line="false" size="small">
            <thead>
              <tr>
                <th>级别</th>
                <th>规则</th>
                <th>节点</th>
                <th>指标</th>
                <th>当前值 / 阈值</th>
                <th>触发时间</th>
                <th>状态</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in alerts" :key="row.id">
                <td>
                  <n-tag size="small" :type="levelTagType(row.level)" round>
                    {{ levelLabel(row.level) }}
                  </n-tag>
                </td>
                <td>{{ row.ruleName }}</td>
                <td class="text-xs">{{ row.nodeKey }}</td>
                <td class="text-xs">{{ row.metricKey }}</td>
                <td class="text-xs">{{ row.metricValue }} / {{ row.threshold }}</td>
                <td class="text-xs">{{ row.alertTime }}</td>
                <td>
                  <n-tag size="small" :type="row.status === 'ACTIVE' ? 'error' : 'success'" round>
                    {{ row.statusText ?? (row.status === 'ACTIVE' ? '告警中' : '已恢复') }}
                  </n-tag>
                </td>
              </tr>
            </tbody>
          </n-table>
          <div v-if="!alerts.length" class="py-10">
            <n-empty description="暂无告警记录" />
          </div>
          <div class="flex justify-end mt-3">
            <n-pagination
              :page="alertPage.page"
              :page-size="alertPage.size"
              :item-count="alertPage.total"
              @update:page="changePage"
            />
          </div>
        </n-spin>
      </n-tab-pane>

      <!-- ============ Tab4 告警规则 ============ -->
      <n-tab-pane name="rules" tab="告警规则">
        <div class="flex justify-end mb-3">
          <n-button type="primary" size="small" @click="openCreate">新增规则</n-button>
        </div>
        <n-spin :show="rulesLoading">
          <n-table :bordered="false" :single-line="false" size="small">
            <thead>
              <tr>
                <th>规则名</th>
                <th>指标</th>
                <th>条件</th>
                <th>级别</th>
                <th>状态</th>
                <th>备注</th>
                <th>更新时间</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="rule in rules" :key="rule.id">
                <td class="font-medium">{{ rule.ruleName }}</td>
                <td class="text-xs">{{ metricLabel(rule.metricKey) }}</td>
                <td class="text-xs">{{ rule.operator }} {{ rule.threshold }}</td>
                <td>
                  <n-tag size="small" :type="levelTagType(rule.level)" round>
                    {{ levelLabel(rule.level) }}
                  </n-tag>
                </td>
                <td>
                  <n-switch :value="rule.enabled === 1" size="small" @update:value="() => toggleRule(rule)" />
                </td>
                <td class="text-xs text-text3">{{ rule.remark || '-' }}</td>
                <td class="text-xs">{{ rule.updateTime || '-' }}</td>
                <td>
                  <div class="flex gap-1">
                    <n-button size="tiny" @click="openEdit(rule)">编辑</n-button>
                    <n-button size="tiny" type="error" quaternary @click="removeRule(rule)">删除</n-button>
                  </div>
                </td>
              </tr>
            </tbody>
          </n-table>
          <div v-if="!rules.length" class="py-10">
            <n-empty description="暂无告警规则" />
          </div>
        </n-spin>
      </n-tab-pane>
    </n-tabs>

    <!-- 新增/编辑规则弹窗 -->
    <n-modal v-model:show="showRuleModal" preset="card" :title="editingRuleId ? '编辑告警规则' : '新增告警规则'" style="width: 520px">
      <n-form label-placement="left" label-width="80px">
        <n-form-item label="规则名">
          <n-input v-model:value="ruleForm.ruleName" placeholder="如：CPU 使用率过高" />
        </n-form-item>
        <n-form-item label="指标">
          <n-select v-model:value="ruleForm.metricKey" :options="metricOptions" />
        </n-form-item>
        <n-form-item label="条件">
          <div class="flex items-center gap-2">
            <n-select v-model:value="ruleForm.operator" :options="operatorOptions" class="w-24" />
            <n-input-number v-model:value="ruleForm.threshold" :min="0" :max="100" class="w-28" />
          </div>
        </n-form-item>
        <n-form-item label="级别">
          <n-radio-group v-model:value="ruleForm.level">
            <n-radio :value="1">警告</n-radio>
            <n-radio :value="2">严重</n-radio>
          </n-radio-group>
        </n-form-item>
        <n-form-item label="备注">
          <n-input v-model:value="ruleForm.remark" placeholder="可选" />
        </n-form-item>
      </n-form>
      <template #footer>
        <div class="flex justify-end gap-2">
          <n-button @click="showRuleModal = false">取消</n-button>
          <n-button type="primary" @click="saveRule">保存</n-button>
        </div>
      </template>
    </n-modal>
  </div>
</template>