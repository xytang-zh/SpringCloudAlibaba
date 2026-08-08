<script setup lang="ts">
/**
 * 服务器监控页（管理员·运维）：实时大盘（WebSocket）+ 历史曲线（ECharts）+ 告警列表。
 * - 实时数据经 /ws/monitor 推送（每 10s 一次快照），首次进入先拉 GET /servers 兜底
 * - 历史曲线按 1h/24h/7d + 指标选择降采样查询
 * - 告警 Tab 分页展示，未读角标 = 告警中数量
 */
import { computed, onMounted, ref } from 'vue'
import VChart from 'vue-echarts'
import { use } from 'echarts/core'
import { CanvasRenderer } from 'echarts/renderers'
import { LineChart } from 'echarts/charts'
import { GridComponent, TooltipComponent, LegendComponent } from 'echarts/components'
import type { EChartsOption } from 'echarts'
import { monitorApi, type MonitorSnapshot, type AlertVO } from '@sca/api'
import { useWebSocket } from '@/hooks/useWebSocket'

// 按需注册 ECharts 模块（避免全量引入）
use([CanvasRenderer, LineChart, GridComponent, TooltipComponent, LegendComponent])

/** 当前 Tab：realtime=实时大盘 history=历史曲线 alerts=告警 */
const activeTab = ref<'realtime' | 'history' | 'alerts'>('realtime')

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

/** 告警级别文案 */
function levelLabel(level: number): string {
  return level === 2 ? '严重' : '警告'
}

/** 告警级别 tag 类型 */
function levelTagType(level: number): 'error' | 'warning' {
  return level === 2 ? 'error' : 'warning'
}

/** 加载告警列表（分页 + 告警中数量） */
async function loadAlerts() {
  alertLoading.value = true
  try {
    const result = await monitorApi.pageAlerts({ page: alertPage.value.page, size: alertPage.value.size })
    alerts.value = result.records
    alertPage.value.total = result.total
    const active = await monitorApi.pageAlerts({ page: 1, size: 1, status: 1 })
    activeCount.value = active.total
  } catch {
    alerts.value = []
  } finally {
    alertLoading.value = false
  }
}

/** 翻页 */
function changePage(page: number) {
  alertPage.value.page = page
  loadAlerts()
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

  // WebSocket 实时推送（组件卸载时自动关闭）
  useWebSocket({
    url: `${window.location.protocol === 'https:' ? 'wss' : 'ws'}://${window.location.host}/ws/monitor`,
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
  <div class="max-w-5xl mx-auto">
    <div class="flex items-center justify-between mb-4">
      <h2 class="text-xl font-semibold text-gray-800">服务器监控</h2>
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
            <div class="bg-white rounded-xl border border-gray-100 p-5">
              <div class="flex items-center justify-between mb-4">
                <n-text class="font-medium text-gray-800">
                  {{ snapshot.host?.hostName || '本机节点' }}
                </n-text>
                <n-tag size="small" round type="success">主机</n-tag>
              </div>
              <div class="grid grid-cols-2 md:grid-cols-3 gap-4">
                <div v-for="card in hostCards" :key="card.label">
                  <div class="flex justify-between text-xs text-gray-400 mb-1">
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
            </div>

            <!-- 应用实例列表 -->
            <div class="bg-white rounded-xl border border-gray-100 p-5">
              <n-text class="font-medium text-gray-800 block mb-3">微服务实例</n-text>
              <div v-if="snapshot.apps?.length" class="space-y-2">
                <div
                  v-for="app in snapshot.apps"
                  :key="app.serviceName + app.instanceId"
                  class="flex items-center justify-between border-b border-gray-50 pb-2"
                >
                  <div class="flex items-center gap-2 min-w-0">
                    <n-tag size="small" :type="app.status === 'UP' ? 'success' : 'error'" round>
                      {{ app.status }}
                    </n-tag>
                    <n-text class="text-sm font-medium text-gray-700 truncate">
                      {{ app.serviceName }}
                    </n-text>
                    <n-text depth="3" class="text-xs truncate">{{ app.instanceId }}</n-text>
                  </div>
                  <div class="flex items-center gap-4 text-xs text-gray-500 shrink-0">
                    <span>堆 {{ app.jvmHeapMaxBytes ? ((app.jvmHeapUsedBytes / app.jvmHeapMaxBytes) * 100).toFixed(0) : '-' }}%</span>
                    <span>线程 {{ app.threadCount }}</span>
                    <span>HTTP {{ app.httpRequestsTotal }}</span>
                  </div>
                </div>
              </div>
              <n-empty v-else description="暂无应用实例数据" class="py-8" />
            </div>
          </div>
          <n-empty v-else-if="!loading" description="暂无监控数据（请确认后端监控服务已启动）" class="py-16" />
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
        <div class="bg-white rounded-xl border border-gray-100 p-4">
          <n-spin :show="chartLoading">
            <VChart
              v-if="points.length"
              :option="chartOption"
              class="h-72"
              autoresize
            />
            <n-empty v-else description="暂无历史数据（采样任务运行中）" class="py-16" />
          </n-spin>
        </div>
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
                  <n-tag size="small" :type="row.status === 1 ? 'error' : 'success'" round>
                    {{ row.status === 1 ? '告警中' : '已恢复' }}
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
    </n-tabs>
  </div>
</template>