package com.zzg.mybatis.generator.util;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;

/**
 * Created by Owen on 8/21/16.
 */
public class ConnectionManager {
    private static final Logger _LOG = LoggerFactory.getLogger(ConnectionManager.class);

    public static Connection getConnection() throws Exception {
        Class.forName("org.sqlite.JDBC");
        File file = ConfigHelper.getConfigFile().getAbsoluteFile();
        _LOG.info("database FilePath :{}", file.getAbsolutePath());
        Connection conn = DriverManager.getConnection("jdbc:sqlite:" + file.getAbsolutePath());
        return conn;
    }
}
