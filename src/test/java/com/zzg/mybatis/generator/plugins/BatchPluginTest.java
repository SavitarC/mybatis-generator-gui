package com.zzg.mybatis.generator.plugins;

import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.SqlSource;
import org.apache.ibatis.scripting.xmltags.XMLLanguageDriver;
import org.mybatis.generator.api.IntrospectedColumn;
import org.mybatis.generator.api.IntrospectedTable;
import org.mybatis.generator.api.dom.java.FullyQualifiedJavaType;
import org.mybatis.generator.api.dom.java.Interface;
import org.mybatis.generator.api.dom.xml.Attribute;
import org.mybatis.generator.api.dom.xml.Document;
import org.mybatis.generator.api.dom.xml.Element;
import org.mybatis.generator.api.dom.xml.XmlElement;
import org.mybatis.generator.codegen.mybatis3.IntrospectedTableMyBatis3Impl;
import org.mybatis.generator.config.Context;
import org.mybatis.generator.config.GeneratedKey;
import org.mybatis.generator.config.ModelType;
import org.mybatis.generator.config.TableConfiguration;
import org.mybatis.generator.internal.rules.ConditionalModelRules;
import org.junit.Test;

import java.sql.Types;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class BatchPluginTest {

    @Test
    public void shouldGenerateSafeSqlForEmptyAndSelectiveBatches() {
        TableFixture fixture = new TableFixture();
        fixture.addPrimaryKey("id", "id", Types.BIGINT, "BIGINT");
        fixture.addColumn("name", "name", Types.VARCHAR, "VARCHAR");
        fixture.addColumn("age", "age", Types.INTEGER, "INTEGER");

        Document document = generateXml(fixture.table);
        SqlSource insert = createSqlSource(findStatement(document, "batchInsert"));
        SqlSource update = createSqlSource(findStatement(document, "batchUpdate"));

        Map<String, Object> parameters = new HashMap<String, Object>();
        parameters.put("list", Collections.emptyList());
        assertSqlEquals("insert into demo_user (id, name, age) select null, null, null where 1 = 0",
                insert.getBoundSql(parameters));
        assertSqlEquals("update demo_user set id = id where 1 = 0", update.getBoundSql(parameters));

        Map<String, Object> first = row(1L, null, null);
        parameters.put("list", Collections.singletonList(first));
        assertSqlEquals("update demo_user set id = id where 1 = 0", update.getBoundSql(parameters));

        Map<String, Object> second = row(2L, "Bob", null);
        parameters.put("list", Arrays.asList(first, second));
        assertSqlEquals("update demo_user set name = case when id = ? then ? else name end "
                + "where id in ( ? , ? )", update.getBoundSql(parameters));

        parameters.put("list", null);
        assertSqlEquals("insert into demo_user (id, name, age) select null, null, null where 1 = 0",
                insert.getBoundSql(parameters));
        assertSqlEquals("update demo_user set id = id where 1 = 0", update.getBoundSql(parameters));
    }

    @Test
    public void shouldUseAllFieldsModelAndHonorColumnMetadata() {
        TableFixture fixture = new TableFixture();
        IntrospectedColumn id = fixture.addPrimaryKey("id", "id", Types.BIGINT, "BIGINT");
        id.setIdentity(true);
        fixture.tableConfiguration.setGeneratedKey(new GeneratedKey("id", "JDBC", true, null));

        IntrospectedColumn name = fixture.addColumn("order", "name", Types.VARCHAR, "VARCHAR");
        name.setColumnNameDelimited(true);
        name.setTypeHandler("com.example.NameTypeHandler");

        IntrospectedColumn computed = fixture.addColumn("computed", "computed", Types.INTEGER, "INTEGER");
        computed.setGeneratedAlways(true);
        fixture.addColumn("payload_a", "payloadA", Types.BLOB, "BLOB");
        fixture.addColumn("payload_b", "payloadB", Types.BLOB, "BLOB");

        Interface mapper = new Interface("demo.Mapper");
        new BatchPlugin().clientGenerated(mapper, null, fixture.table);
        String javaContent = mapper.getFormattedContent();
        assertTrue(javaContent, javaContent.contains("List<RowWithBLOBs> list"));

        String xml = generateXml(fixture.table).getFormattedContent();
        assertTrue(xml, xml.contains("useGeneratedKeys=\"true\""));
        assertTrue(xml, xml.contains("keyProperty=\"id\""));
        assertTrue(xml, xml.contains("keyColumn=\"id\""));
        assertTrue(xml, xml.contains("`order`"));
        assertTrue(xml, xml.contains("typeHandler=com.example.NameTypeHandler"));
        assertFalse(xml, xml.contains("computed"));
    }

    @Test
    public void shouldIgnoreNonJdbcGeneratedKeyAndSkipMeaninglessUpdate() {
        TableFixture fixture = new TableFixture();
        IntrospectedColumn id = fixture.addPrimaryKey("id", "id", Types.BIGINT, "BIGINT");
        id.setIdentity(true);
        fixture.tableConfiguration.setGeneratedKey(
                new GeneratedKey("id", "SELECT LAST_INSERT_ID()", true, null));
        IntrospectedColumn computed = fixture.addColumn("computed", "computed", Types.INTEGER, "INTEGER");
        computed.setGeneratedAlways(true);

        Interface mapper = new Interface("demo.Mapper");
        new BatchPlugin().clientGenerated(mapper, null, fixture.table);
        assertFalse(mapper.getFormattedContent(), mapper.getFormattedContent().contains("batchUpdate"));

        String xml = generateXml(fixture.table).getFormattedContent();
        assertFalse(xml, xml.contains("useGeneratedKeys"));
        assertFalse(xml, xml.contains("id=\"batchUpdate\""));
        assertFalse(xml, xml.contains("computed"));
    }

    private Map<String, Object> row(Long id, String name, Integer age) {
        Map<String, Object> row = new HashMap<String, Object>();
        row.put("id", id);
        row.put("name", name);
        row.put("age", age);
        return row;
    }

    private Document generateXml(IntrospectedTable table) {
        Document document = new Document();
        document.setRootElement(new XmlElement("mapper"));
        new BatchPlugin().sqlMapDocumentGenerated(document, table);
        return document;
    }

    private XmlElement findStatement(Document document, String id) {
        for (Element element : document.getRootElement().getElements()) {
            if (!(element instanceof XmlElement)) {
                continue;
            }
            XmlElement xmlElement = (XmlElement) element;
            for (Attribute attribute : xmlElement.getAttributes()) {
                if ("id".equals(attribute.getName()) && id.equals(attribute.getValue())) {
                    return xmlElement;
                }
            }
        }
        return null;
    }

    private SqlSource createSqlSource(XmlElement statement) {
        assertNotNull(statement);
        String xml = statement.getFormattedContent(0);
        int bodyStart = xml.indexOf('>') + 1;
        int bodyEnd = xml.lastIndexOf("</" + statement.getName() + ">");
        String script = "<script>" + xml.substring(bodyStart, bodyEnd) + "</script>";
        return new XMLLanguageDriver().createSqlSource(
                new org.apache.ibatis.session.Configuration(), script, Map.class);
    }

    private void assertSqlEquals(String expected, BoundSql boundSql) {
        String actual = boundSql.getSql().trim().replaceAll("\\s+", " ");
        assertEquals(expected, actual);
    }

    private static class TableFixture {
        private final Context context;
        private final TableConfiguration tableConfiguration;
        private final IntrospectedTable table;

        private TableFixture() {
            context = new Context(ModelType.CONDITIONAL);
            context.addProperty("beginningDelimiter", "`");
            context.addProperty("endingDelimiter", "`");

            tableConfiguration = new TableConfiguration(context);
            tableConfiguration.setTableName("demo_user");

            table = new IntrospectedTableMyBatis3Impl();
            table.setContext(context);
            table.setTableConfiguration(tableConfiguration);
            table.setBaseRecordType("demo.Row");
            table.setRecordWithBLOBsType("demo.RowWithBLOBs");
            table.setPrimaryKeyType("demo.RowKey");
            table.setSqlMapFullyQualifiedRuntimeTableName("demo_user");
            table.setRules(new ConditionalModelRules(table));
        }

        private IntrospectedColumn addPrimaryKey(String columnName, String property, int jdbcType,
                                                 String jdbcTypeName) {
            IntrospectedColumn column = addColumn(columnName, property, jdbcType, jdbcTypeName);
            table.addPrimaryKeyColumn(columnName);
            return column;
        }

        private IntrospectedColumn addColumn(String columnName, String property, int jdbcType,
                                             String jdbcTypeName) {
            IntrospectedColumn column = new IntrospectedColumn();
            column.setActualColumnName(columnName);
            column.setJavaProperty(property);
            column.setJdbcType(jdbcType);
            column.setJdbcTypeName(jdbcTypeName);
            column.setFullyQualifiedJavaType(new FullyQualifiedJavaType("java.lang.Object"));
            column.setContext(context);
            table.addColumn(column);
            return column;
        }
    }
}
