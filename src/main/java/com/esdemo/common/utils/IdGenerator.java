package com.esdemo.common.utils;

import java.lang.management.ManagementFactory;
import java.net.NetworkInterface;
import java.util.Enumeration;
import java.util.concurrent.atomic.AtomicLong;

/**
 * JVM级别唯一ID生成器
 * 基于时间戳 + 机器标识 + 序列号生成唯一ID
 * 非UUID实现，生成的ID为长整型，有序且唯一
 */
public class IdGenerator {

    private static final IdGenerator INSTANCE = new IdGenerator();

    /**
     * 起始时间戳 (2024-01-01 00:00:00)
     */
    private static final long EPOCH = 1704067200000L;

    /**
     * 机器标识所占位数
     */
    private static final long MACHINE_BITS = 10L;

    /**
     * 序列号所占位数
     */
    private static final long SEQUENCE_BITS = 12L;

    /**
     * 机器标识最大值 (1023)
     */
    private static final long MAX_MACHINE_NUM = ~(-1L << MACHINE_BITS);

    /**
     * 序列号掩码 (4095)
     */
    private static final long SEQUENCE_MASK = ~(-1L << SEQUENCE_BITS);

    /**
     * 机器标识左移位数
     */
    private static final long MACHINE_SHIFT = SEQUENCE_BITS;

    /**
     * 时间戳左移位数
     */
    private static final long TIMESTAMP_SHIFT = MACHINE_BITS + SEQUENCE_BITS;

    /**
     * 机器标识
     */
    private final long machineId;

    /**
     * 序列号
     */
    private final AtomicLong sequence = new AtomicLong(0L);

    /**
     * 上次生成ID的时间戳
     */
    private long lastTimestamp = -1L;

    private IdGenerator() {
        this.machineId = generateMachineId();
    }

    /**
     * 获取单例实例
     *
     * @return IdGenerator实例
     */
    public static IdGenerator getInstance() {
        return INSTANCE;
    }

    /**
     * 生成下一个唯一ID
     *
     * @return 唯一ID
     */
    public synchronized long nextId() {
        long timestamp = currentTimeMillis();

        if (timestamp < lastTimestamp) {
            throw new RuntimeException(String.format("时钟回拨，拒绝生成ID，上次时间戳: %d, 当前时间戳: %d", lastTimestamp, timestamp));
        }

        if (timestamp == lastTimestamp) {
            long seq = (sequence.getAndIncrement() & SEQUENCE_MASK);
            if (seq == 0) {
                timestamp = waitNextMillis(lastTimestamp);
            }
        } else {
            sequence.set(0L);
        }

        lastTimestamp = timestamp;

        return ((timestamp - EPOCH) << TIMESTAMP_SHIFT)
                | (machineId << MACHINE_SHIFT)
                | sequence.get();
    }

    /**
     * 生成字符串形式的唯一ID
     *
     * @return 唯一ID字符串
     */
    public String nextIdStr() {
        return String.valueOf(nextId());
    }

    /**
     * 等待下一毫秒
     *
     * @param lastTimestamp 上次时间戳
     * @return 新的时间戳
     */
    private long waitNextMillis(long lastTimestamp) {
        long timestamp = currentTimeMillis();
        while (timestamp <= lastTimestamp) {
            timestamp = currentTimeMillis();
        }
        return timestamp;
    }

    /**
     * 获取当前时间戳
     *
     * @return 当前时间戳
     */
    private long currentTimeMillis() {
        return System.currentTimeMillis();
    }

    /**
     * 生成机器标识
     * 基于MAC地址和进程ID生成
     *
     * @return 机器标识
     */
    private long generateMachineId() {
        try {
            StringBuilder sb = new StringBuilder();

            // 获取MAC地址
            Enumeration<NetworkInterface> networkInterfaces = NetworkInterface.getNetworkInterfaces();
            while (networkInterfaces.hasMoreElements()) {
                NetworkInterface networkInterface = networkInterfaces.nextElement();
                byte[] mac = networkInterface.getHardwareAddress();
                if (mac != null && mac.length > 0) {
                    for (byte b : mac) {
                        sb.append(String.format("%02X", b));
                    }
                    break;
                }
            }

            // 如果未获取到MAC地址，使用JVM名称
            if (sb.length() == 0) {
                sb.append(ManagementFactory.getRuntimeMXBean().getName());
            }

            String machineString = sb.toString();
            long machineHash = machineString.hashCode() & 0xFFFFFFFFL;

            return machineHash % (MAX_MACHINE_NUM + 1);
        } catch (Exception e) {
            // 异常情况下使用时间戳和随机数
            return (System.currentTimeMillis() ^ Thread.currentThread().getId()) % (MAX_MACHINE_NUM + 1);
        }
    }

    /**
     * 从ID中解析时间戳
     *
     * @param id ID值
     * @return 时间戳
     */
    public static long parseTimestamp(long id) {
        return (id >> TIMESTAMP_SHIFT) + EPOCH;
    }

    /**
     * 从ID中解析机器标识
     *
     * @param id ID值
     * @return 机器标识
     */
    public static long parseMachineId(long id) {
        return (id >> MACHINE_SHIFT) & MAX_MACHINE_NUM;
    }

    /**
     * 从ID中解析序列号
     *
     * @param id ID值
     * @return 序列号
     */
    public static long parseSequence(long id) {
        return id & SEQUENCE_MASK;
    }
}

