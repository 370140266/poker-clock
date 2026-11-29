package com.pokerclock;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.io.File;
import java.io.RandomAccessFile;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

@SpringBootApplication
@MapperScan("com.pokerclock.service.mapper")
@EnableScheduling
public class PokerClockApplication {

    private static RandomAccessFile lockRaf;
    private static FileLock instanceLock;

    public static void main(String[] args) throws Exception {
        prepareDataDirectory();
        acquireInstanceLock();
        Runtime.getRuntime().addShutdownHook(new Thread(PokerClockApplication::releaseInstanceLock, "pokerclock-lock-releaser"));
        ConfigurableApplicationContext context = SpringApplication.run(PokerClockApplication.class, args);
        context.registerShutdownHook();
    }

    private static void prepareDataDirectory() throws Exception {
        String dbPath = System.getenv("POKERCLOCK_DB_PATH");
        if (dbPath == null || dbPath.trim().isEmpty()) {
            dbPath = "./data/pokerclock.db";
        }
        Path db = Paths.get(dbPath).toAbsolutePath();
        Path parent = db.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.createDirectories(Paths.get("data"));
    }

    private static void acquireInstanceLock() throws Exception {
        File lockFile = new File("data/pokerclock.lock");
        lockRaf = new RandomAccessFile(lockFile, "rw");
        FileChannel channel = lockRaf.getChannel();
        try {
            instanceLock = channel.tryLock();
        } catch (OverlappingFileLockException e) {
            instanceLock = null;
        }
        if (instanceLock == null) {
            System.err.println("PokerClock 已经在另一个进程中运行（data/pokerclock.lock 被占用）。");
            System.exit(1);
        }
        lockRaf.write(("pid=" + currentPid() + "\n").getBytes("UTF-8"));
        lockRaf.getChannel().force(true);
    }

    private static String currentPid() {
        try {
            java.lang.management.RuntimeMXBean bean = java.lang.management.ManagementFactory.getRuntimeMXBean();
            return bean.getName();
        } catch (Exception e) {
            return "unknown";
        }
    }

    private static void releaseInstanceLock() {
        try {
            if (instanceLock != null && instanceLock.isValid()) {
                instanceLock.release();
            }
        } catch (Exception ignored) {
        }
        try {
            if (lockRaf != null) {
                lockRaf.close();
            }
        } catch (Exception ignored) {
        }
    }
}
