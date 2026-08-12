<script setup lang="ts">
/**
 * 操作日志归档查询页（管理员·运维）：按月分页检索归档冷表中的历史操作日志。
 * - 月份选择用 n-date-picker（month 类型），选中后格式化为 yyyyMM 提交
 * - 冷表由 XXL-JOB 归档任务从 MongoDB operation_log 按月写入，本页为审计消费方
 */
import { onMounted, ref } from 'vue'
import { logApi, type OperationLogArchiveVO } from '@sca/api'

/** 当前查询月份（yyyyMM，空串=后端默认当月） */
const month = ref('')
/** n-date-picker 选中值（时间戳，month 类型） */
const monthTs = ref<number | null>(null)
/** 归档日志列表 */
const logs = ref<OperationLogArchiveVO[]>([])
/** 总数（分页用） */
const total = ref(0)
/** 当前页码 */
const page = ref(1)
/** 每页条数 */
const size = 10
/** 加载中标识 */
const loading = ref(false)

/** 月份选择变化：yyyyMM 格式化后查询 */
function onMonthChange(value: number | null) {
  monthTs.value = value
  if (value) {
    const d = new Date(value)
    month.value = `${d.getFullYear()}${String(d.getMonth() + 1).padStart(2, '0')}`
  } else {
    month.value = ''
  }
  page.value = 1
  load()
}

/** 分页加载归档日志 */
async function load() {
  loading.value = true
  try {
    const data = await logApi.pageArchivedLogs(month.value || undefined, page.value, size)
    logs.value = data.records
    total.value = data.total
  } finally {
    loading.value = false
  }
}

/** 翻页（clamp：页码下限 1，防非法值触发越界请求） */
function changePage(next: number) {
  page.value = Math.max(1, next)
  load()
}

/** 时间格式化：ISO 裁剪为 "YYYY-MM-DD HH:mm" */
function formatTime(value?: string): string {
  if (!value) {
    return '-'
  }
  return value.replace('T', ' ').slice(0, 16)
}

/** 耗时展示：毫秒转秒（<1000ms 显示毫秒） */
function formatCost(cost: number): string {
  if (cost == null) {
    return '-'
  }
  return cost >= 1000 ? `${(cost / 1000).toFixed(1)}s` : `${cost}ms`
}

onMounted(load)
</script>

<template>
  <div class="w-full">
    <div class="flex items-center justify-between mb-4">
      <div class="flex items-center gap-3">
        <n-date-picker
          v-model:value="monthTs"
          type="month"
          clearable
          size="small"
          style="width: 160px"
          @update:value="onMonthChange"
        />
        <n-text depth="3" class="text-xs">选择月份查询归档冷表（空 = 当月）</n-text>
      </div>
      <n-text depth="3" class="text-body">共 {{ total }} 条</n-text>
    </div>

    <n-spin :show="loading">
      <n-table :bordered="false" :single-line="false" size="small">
        <thead>
          <tr>
            <th>操作人</th>
            <th>模块</th>
            <th>动作</th>
            <th>请求</th>
            <th>参数</th>
            <th>结果</th>
            <th>耗时</th>
            <th>IP</th>
            <th>时间</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in logs" :key="row.mongoId">
            <td class="text-xs">{{ row.username || '-' }}</td>
            <td class="text-xs">{{ row.module || '-' }}</td>
            <td class="text-xs">{{ row.action || '-' }}</td>
            <td class="text-xs">
              <span class="text-gray-500">{{ row.requestMethod }}</span>
              <span class="ml-1 text-gray-600">{{ row.requestUri }}</span>
            </td>
            <td class="text-xs text-gray-400 max-w-40 truncate">{{ row.params || '-' }}</td>
            <td class="text-xs">{{ row.resultMsg || '-' }}</td>
            <td class="text-xs">{{ formatCost(row.costMs) }}</td>
            <td class="text-xs">{{ row.ip || '-' }}</td>
            <td class="text-xs">{{ formatTime(row.createTime) }}</td>
          </tr>
        </tbody>
      </n-table>
      <div v-if="!logs.length" class="py-10">
        <n-empty description="该月份暂无归档日志" />
      </div>
      <div v-if="total > size" class="flex justify-end mt-3">
        <n-pagination
          :page="page"
          :page-size="size"
          :item-count="total"
          @update:page="changePage"
        />
      </div>
    </n-spin>
  </div>
</template>