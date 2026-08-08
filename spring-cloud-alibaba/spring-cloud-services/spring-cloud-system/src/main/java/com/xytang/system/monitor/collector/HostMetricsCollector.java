package com.xytang.system.monitor.collector;

import com.xytang.system.monitor.vo.HostMetricVO;
import lombok.extern.slf4j.Slf4j;
import oshi.SystemInfo;
import oshi.hardware.CentralProcessor;
import oshi.hardware.GlobalMemory;
import oshi.hardware.HardwareAbstractionLayer;
import oshi.hardware.NetworkIF;
import oshi.software.os.OperatingSystem;
import oshi.software.os.OSFileStore;
import oshi.software.os.OSProcess;
import org.springframework.stereotype.Component;

/**
 * 主机指标采集器：基于 OSHI 采集 system 服务所在本机的 CPU/内存/磁盘/网络/线程。
 *
 * <p>网络速度按两次采样的字节差 / 时间差计算，首次采样因无历史值返回 0。
 * CPU 使用率使用 {@code getSystemCpuLoad()}（自上次调用至今的平均负载），首次调用返回 0。</p>
 */
@Slf4j
@Component
public class HostMetricsCollector {

    /** 百分比换算因子（0-1 → 0-100） */
    private static final double PERCENT_FACTOR = 100.0;
    /** 毫秒转秒 */
    private static final double MS_PER_SECOND = 1000.0;

    private final SystemInfo systemInfo = new SystemInfo();

    /** 上次网络入字节（用于计算速率） */
    private long lastNetIn;
    /** 上次网络出字节（用于计算速率） */
    private long lastNetOut;
    /** 上次采样时间戳（毫秒） */
    private long lastSampleTime;

    /**
     * 采集本机主机指标。
     *
     * @return 主机指标 VO（含 CPU/内存/磁盘/网络/线程）
     */
    public HostMetricVO collect() {
        HardwareAbstractionLayer hardware = systemInfo.getHardware();
        OperatingSystem os = systemInfo.getOperatingSystem();
        CentralProcessor processor = hardware.getProcessor();
        GlobalMemory memory = hardware.getMemory();

        HostMetricVO vo = new HostMetricVO();
        vo.setHostName(os.getNetworkParams().getHostName());

        // CPU：使用率（0-100）+ 1 分钟负载 + 核数
        double cpuUsage = processor.getSystemCpuLoad(0) * PERCENT_FACTOR;
        vo.setCpuUsage(Math.max(0, cpuUsage));
        double[] loadAvg = processor.getSystemLoadAverage(1);
        vo.setSystemLoad(loadAvg.length > 0 ? Math.max(0, loadAvg[0]) : 0);
        vo.setCpuCoreCount(processor.getLogicalProcessorCount());

        // 内存：总量/已用/使用率
        long memoryTotal = memory.getTotal();
        long memoryUsed = memoryTotal - memory.getAvailable();
        vo.setMemoryTotal(memoryTotal);
        vo.setMemoryUsed(memoryUsed);
        vo.setMemoryUsage(percent(memoryUsed, memoryTotal));

        // 磁盘：聚合所有可见文件系统
        long diskTotal = 0;
        long diskUsable = 0;
        try {
            for (OSFileStore store : os.getFileSystem().getFileStores()) {
                long totalSpace = store.getTotalSpace();
                if (totalSpace > 0) {
                    diskTotal += totalSpace;
                    diskUsable += store.getUsableSpace();
                }
            }
        } catch (RuntimeException e) {
            log.warn("读取磁盘文件系统信息失败: {}", e.getMessage());
        }
        long diskUsed = diskTotal - diskUsable;
        vo.setDiskTotal(diskTotal);
        vo.setDiskUsed(diskUsed);
        vo.setDiskUsage(percent(diskUsed, diskTotal));

        // 网络：两次采样差值计算速率
        long netIn = 0;
        long netOut = 0;
        for (NetworkIF nif : hardware.getNetworkIFs(false)) {
            netIn += nif.getBytesRecv();
            netOut += nif.getBytesSent();
        }
        long now = System.currentTimeMillis();
        if (lastSampleTime > 0 && now > lastSampleTime) {
            double seconds = (now - lastSampleTime) / MS_PER_SECOND;
            vo.setNetworkIn((long) Math.max(0, (netIn - lastNetIn) / seconds));
            vo.setNetworkOut((long) Math.max(0, (netOut - lastNetOut) / seconds));
        } else {
            vo.setNetworkIn(0);
            vo.setNetworkOut(0);
        }
        lastNetIn = netIn;
        lastNetOut = netOut;
        lastSampleTime = now;

        // 线程数：统计本进程（自身）线程数，避免整机线程数在容器内不可读时失真
        vo.setThreadCount(countProcessThreads(os));
        return vo;
    }

    /**
     * 计算已用/总量百分比（0-100），总量为 0 时返回 0。
     *
     * @param used  已用
     * @param total 总量
     * @return 使用率（0-100）
     */
    private double percent(long used, long total) {
        if (total <= 0) {
            return 0;
        }
        return used * PERCENT_FACTOR / total;
    }

    /**
     * 统计当前 JVM 进程的线程数（OSHI 按 PID 过滤）。
     *
     * @param os 操作系统信息
     * @return 线程数（获取失败返回 0）
     */
    private int countProcessThreads(OperatingSystem os) {
        long pid = ProcessHandle.current().pid();
        try {
            OSProcess process = os.getProcess((int) pid);
            if (process != null) {
                return process.getThreadCount();
            }
        } catch (RuntimeException e) {
            log.warn("读取进程线程数失败: {}", e.getMessage());
        }
        return 0;
    }
}