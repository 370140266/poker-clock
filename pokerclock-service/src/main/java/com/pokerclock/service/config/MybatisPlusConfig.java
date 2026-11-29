package com.pokerclock.service.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MybatisPlusConfig {

    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.SQLITE));
        return interceptor;
    }

    @Bean
    public MetaObjectHandler auditMetaObjectHandler() {
        return new AuditMetaObjectHandler();
    }

    public static class AuditMetaObjectHandler implements MetaObjectHandler {

        @Override
        public void insertFill(MetaObject metaObject) {
            long now = System.currentTimeMillis();
            if (metaObject.hasSetter("createdAt") && getFieldValByName("createdAt", metaObject) == null) {
                setFieldValByName("createdAt", now, metaObject);
            }
            if (metaObject.hasSetter("updatedAt") && getFieldValByName("updatedAt", metaObject) == null) {
                setFieldValByName("updatedAt", now, metaObject);
            }
        }

        @Override
        public void updateFill(MetaObject metaObject) {
            if (metaObject.hasSetter("updatedAt")) {
                setFieldValByName("updatedAt", System.currentTimeMillis(), metaObject);
            }
        }
    }
}
