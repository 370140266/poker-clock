package com.pokerclock.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

@Service
public class BackupService {

    private final JdbcTemplate jdbcTemplate;

    public BackupService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public BackupFile snapshot() {
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        Path target = Paths.get(System.getProperty("java.io.tmpdir"),
                "pokerclock-backup-" + stamp + "-" + UUID.randomUUID().toString().substring(0, 8) + ".db");
        try {
            String path = target.toAbsolutePath().toString().replace("'", "''");
            // VACUUM INTO 生成一致快照，包含 WAL 中已提交的数据
            jdbcTemplate.execute("VACUUM INTO '" + path + "'");
            byte[] bytes = Files.readAllBytes(target);
            BackupFile file = new BackupFile();
            file.setFilename("pokerclock-" + stamp + ".db");
            file.setData(bytes);
            return file;
        } catch (IOException e) {
            throw new IllegalStateException("读取数据库备份失败", e);
        } finally {
            try {
                Files.deleteIfExists(target);
            } catch (IOException ignored) {
                // 临时文件清理失败不影响下载
            }
        }
    }

    public static class BackupFile {
        private String filename;
        private byte[] data;

        public String getFilename() {
            return filename;
        }

        public void setFilename(String filename) {
            this.filename = filename;
        }

        public byte[] getData() {
            return data;
        }

        public void setData(byte[] data) {
            this.data = data;
        }
    }
}
