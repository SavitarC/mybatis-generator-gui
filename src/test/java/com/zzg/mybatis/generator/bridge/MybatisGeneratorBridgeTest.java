package com.zzg.mybatis.generator.bridge;

import com.zzg.mybatis.generator.model.DatabaseConfig;
import com.zzg.mybatis.generator.model.DbType;
import com.zzg.mybatis.generator.model.GeneratorConfig;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

public class MybatisGeneratorBridgeTest {

    @Test
    public void shouldRejectBatchGenerationForNonMySqlDatabase() throws Exception {
        GeneratorConfig generatorConfig = new GeneratorConfig();
        generatorConfig.setUseBatchInsert(true);

        DatabaseConfig databaseConfig = new DatabaseConfig();
        databaseConfig.setDbType(DbType.PostgreSQL.name());

        MybatisGeneratorBridge bridge = new MybatisGeneratorBridge();
        bridge.setGeneratorConfig(generatorConfig);
        bridge.setDatabaseConfig(databaseConfig);

        try {
            bridge.generate();
            fail("Expected batch generation to reject PostgreSQL");
        } catch (IllegalArgumentException e) {
            assertEquals("批量插入/更新目前仅支持 MySQL 和 MySQL 8", e.getMessage());
        }
    }
}
