package com.zzg.mybatis.generator.util;

import org.junit.Test;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.junit.Assert.assertEquals;

public class SqliteJdbcTest {
	private static final String CONFIG_DIRECTORY_PROPERTY = "mybatis.generator.configDirectory";

    @Test
    public void shouldLoadNativeDriverAndOpenInMemoryDatabase() throws Exception {
        Class.forName("org.sqlite.JDBC");
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite::memory:");
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("select 1")) {
            assertEquals(1, resultSet.getInt(1));
        }
    }

	@Test
	public void shouldCreateAndOpenConfigDatabaseOutsideWorkingDirectory() throws Exception {
		Path configDirectory = Files.createTempDirectory("mybatis-generator-config");
		String previousDirectory = System.getProperty(CONFIG_DIRECTORY_PROPERTY);
		System.setProperty(CONFIG_DIRECTORY_PROPERTY, configDirectory.toString());
		try {
			ConfigHelper.createEmptyFiles();
			File configFile = ConfigHelper.getConfigFile();
			assertEquals(configDirectory.resolve("sqlite3.db").toFile().getCanonicalFile(),
					configFile.getCanonicalFile());
			try (Connection connection = ConnectionManager.getConnection();
				 Statement statement = connection.createStatement();
				 ResultSet resultSet = statement.executeQuery("select count(*) from dbs")) {
				resultSet.next();
				assertEquals(0, resultSet.getInt(1));
			}
		} finally {
			if (previousDirectory == null) {
				System.clearProperty(CONFIG_DIRECTORY_PROPERTY);
			} else {
				System.setProperty(CONFIG_DIRECTORY_PROPERTY, previousDirectory);
			}
			Files.deleteIfExists(configDirectory.resolve("sqlite3.db"));
			Files.deleteIfExists(configDirectory);
		}
	}
}
