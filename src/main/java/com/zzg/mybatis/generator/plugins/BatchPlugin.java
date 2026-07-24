package com.zzg.mybatis.generator.plugins;

import org.mybatis.generator.api.IntrospectedColumn;
import org.mybatis.generator.api.IntrospectedTable;
import org.mybatis.generator.api.PluginAdapter;
import org.mybatis.generator.api.dom.java.FullyQualifiedJavaType;
import org.mybatis.generator.api.dom.java.Interface;
import org.mybatis.generator.api.dom.java.Method;
import org.mybatis.generator.api.dom.java.Parameter;
import org.mybatis.generator.api.dom.java.TopLevelClass;
import org.mybatis.generator.api.dom.xml.Attribute;
import org.mybatis.generator.api.dom.xml.Document;
import org.mybatis.generator.api.dom.xml.TextElement;
import org.mybatis.generator.api.dom.xml.XmlElement;
import org.mybatis.generator.codegen.mybatis3.ListUtilities;
import org.mybatis.generator.codegen.mybatis3.MyBatis3FormattingUtilities;
import org.mybatis.generator.config.GeneratedKey;

import java.util.List;

/**
 * 批量插入和批量更新插件 (MySQL CASE WHEN 版本)。
 * 特性：
 * 1. batchInsert: 高性能全量插入 (insert values (),()...)
 * 2. batchUpdate: Selective 模式，使用 CASE WHEN 语法，不需要 allowMultiQueries=true
 */
public class BatchPlugin extends PluginAdapter {

    @Override
    public boolean validate(List<String> warnings) {
        return true;
    }

    @Override
    public boolean clientGenerated(Interface interfaze, TopLevelClass topLevelClass,
                                   IntrospectedTable introspectedTable) {
        FullyQualifiedJavaType recordType = introspectedTable.getRules().calculateAllFieldsClass();
        FullyQualifiedJavaType parameterType = new FullyQualifiedJavaType("java.util.List");
        parameterType.addTypeArgument(recordType);

        Method batchInsert = new Method("batchInsert");
        batchInsert.setReturnType(FullyQualifiedJavaType.getIntInstance());
        batchInsert.addParameter(new Parameter(parameterType, "list", "@Param(\"list\")"));
        batchInsert.addJavaDocLine("/**");
        batchInsert.addJavaDocLine(" * 批量插入 (全量模式)");
        batchInsert.addJavaDocLine(" * list 为 null 或空集合时返回 0");
        batchInsert.addJavaDocLine(" * @param list 实体列表");
        batchInsert.addJavaDocLine(" */");
        interfaze.addMethod(batchInsert);

        if (canGenerateBatchUpdate(introspectedTable)) {
            Method batchUpdate = new Method("batchUpdate");
            batchUpdate.setReturnType(FullyQualifiedJavaType.getIntInstance());
            batchUpdate.addParameter(new Parameter(parameterType, "list", "@Param(\"list\")"));
            batchUpdate.addJavaDocLine("/**");
            batchUpdate.addJavaDocLine(" * 批量更新 (Selective 模式)");
            batchUpdate.addJavaDocLine(" * 使用 CASE WHEN 语法，null 值不更新，不需开启 allowMultiQueries");
            batchUpdate.addJavaDocLine(" * list 为空或整批没有可更新字段时返回 0");
            batchUpdate.addJavaDocLine(" * @param list 实体列表");
            batchUpdate.addJavaDocLine(" */");
            interfaze.addMethod(batchUpdate);
        }

        interfaze.addImportedType(new FullyQualifiedJavaType("org.apache.ibatis.annotations.Param"));
        interfaze.addImportedType(new FullyQualifiedJavaType("java.util.List"));
        interfaze.addImportedType(recordType);
        return true;
    }

    @Override
    public boolean sqlMapDocumentGenerated(Document document, IntrospectedTable introspectedTable) {
        addBatchInsertXml(document, introspectedTable);
        if (canGenerateBatchUpdate(introspectedTable)) {
            addBatchUpdateXml(document, introspectedTable);
        }
        return true;
    }

    private void addBatchInsertXml(Document document, IntrospectedTable introspectedTable) {
        List<IntrospectedColumn> columns = ListUtilities.removeIdentityAndGeneratedAlwaysColumns(
                introspectedTable.getAllColumns());
        String tableName = introspectedTable.getFullyQualifiedTableNameAtRuntime();

        XmlElement insertElement = new XmlElement("insert");
        insertElement.addAttribute(new Attribute("id", "batchInsert"));
        insertElement.addAttribute(new Attribute("parameterType", "java.util.List"));

        GeneratedKey generatedKey = introspectedTable.getGeneratedKey();
        if (generatedKey != null && generatedKey.isJdbcStandard()) {
            insertElement.addAttribute(new Attribute("useGeneratedKeys", "true"));
            String keyColumn = generatedKey.getColumn();
            for (IntrospectedColumn column : introspectedTable.getAllColumns()) {
                if (column.getActualColumnName().equals(keyColumn)) {
                    insertElement.addAttribute(new Attribute("keyProperty", column.getJavaProperty()));
                    insertElement.addAttribute(new Attribute("keyColumn", column.getActualColumnName()));
                    break;
                }
            }
        }

        StringBuilder columnsClause = new StringBuilder("insert into ").append(tableName).append(" (");
        StringBuilder valuesClause = new StringBuilder("(");
        for (int i = 0; i < columns.size(); i++) {
            IntrospectedColumn column = columns.get(i);
            if (i > 0) {
                columnsClause.append(", ");
                valuesClause.append(", ");
            }
            columnsClause.append(MyBatis3FormattingUtilities.getEscapedColumnName(column));
            valuesClause.append(MyBatis3FormattingUtilities.getParameterClause(column, "item."));
        }
        columnsClause.append(") values ");
        valuesClause.append(")");

        XmlElement chooseElement = new XmlElement("choose");
        XmlElement whenElement = new XmlElement("when");
        whenElement.addAttribute(new Attribute("test", "list != null and list.size() > 0"));
        whenElement.addElement(new TextElement(columnsClause.toString()));

        XmlElement foreachElement = new XmlElement("foreach");
        foreachElement.addAttribute(new Attribute("collection", "list"));
        foreachElement.addAttribute(new Attribute("item", "item"));
        foreachElement.addAttribute(new Attribute("separator", ","));
        foreachElement.addElement(new TextElement(valuesClause.toString()));
        whenElement.addElement(foreachElement);
        chooseElement.addElement(whenElement);

        XmlElement otherwiseElement = new XmlElement("otherwise");
        otherwiseElement.addElement(new TextElement(buildEmptyInsertSql(tableName, columns)));
        chooseElement.addElement(otherwiseElement);
        insertElement.addElement(chooseElement);
        document.getRootElement().addElement(insertElement);
    }

    private void addBatchUpdateXml(Document document, IntrospectedTable introspectedTable) {
        XmlElement updateElement = new XmlElement("update");
        updateElement.addAttribute(new Attribute("id", "batchUpdate"));
        updateElement.addAttribute(new Attribute("parameterType", "java.util.List"));

        String tableName = introspectedTable.getFullyQualifiedTableNameAtRuntime();
        List<IntrospectedColumn> primaryKeys = introspectedTable.getPrimaryKeyColumns();
        List<IntrospectedColumn> updateColumns = getUpdateColumns(introspectedTable);

        addHasUpdatesBinding(updateElement, primaryKeys, updateColumns);

        XmlElement chooseElement = new XmlElement("choose");
        XmlElement whenElement = new XmlElement("when");
        whenElement.addAttribute(new Attribute("test", "_hasBatchUpdates"));
        whenElement.addElement(new TextElement("update " + tableName));

        XmlElement trimSetElement = new XmlElement("trim");
        trimSetElement.addAttribute(new Attribute("prefix", "set"));
        trimSetElement.addAttribute(new Attribute("suffixOverrides", ","));

        for (IntrospectedColumn column : updateColumns) {
            String columnName = MyBatis3FormattingUtilities.getEscapedColumnName(column);
            XmlElement columnTrim = new XmlElement("trim");
            columnTrim.addAttribute(new Attribute("prefix", columnName + " = case"));
            columnTrim.addAttribute(new Attribute("suffix", "else " + columnName + " end,"));

            XmlElement foreach = new XmlElement("foreach");
            foreach.addAttribute(new Attribute("collection", "list"));
            foreach.addAttribute(new Attribute("item", "item"));

            XmlElement ifNotNull = new XmlElement("if");
            ifNotNull.addAttribute(new Attribute("test",
                    buildPrimaryKeyNotNullTest(primaryKeys) + " and item."
                            + column.getJavaProperty() + " != null"));

            StringBuilder whenClause = new StringBuilder("when ");
            for (int i = 0; i < primaryKeys.size(); i++) {
                IntrospectedColumn primaryKey = primaryKeys.get(i);
                if (i > 0) {
                    whenClause.append(" and ");
                }
                whenClause.append(MyBatis3FormattingUtilities.getEscapedColumnName(primaryKey));
                whenClause.append(" = ");
                whenClause.append(MyBatis3FormattingUtilities.getParameterClause(primaryKey, "item."));
            }
            whenClause.append(" then ");
            whenClause.append(MyBatis3FormattingUtilities.getParameterClause(column, "item."));

            ifNotNull.addElement(new TextElement(whenClause.toString()));
            foreach.addElement(ifNotNull);
            columnTrim.addElement(foreach);
            trimSetElement.addElement(columnTrim);
        }
        whenElement.addElement(trimSetElement);

        if (primaryKeys.size() == 1) {
            IntrospectedColumn primaryKey = primaryKeys.get(0);
            whenElement.addElement(new TextElement("where "
                    + MyBatis3FormattingUtilities.getEscapedColumnName(primaryKey) + " in "));

            XmlElement whereForeach = createWhereForeach();
            XmlElement validItem = new XmlElement("if");
            validItem.addAttribute(new Attribute("test", buildPrimaryKeyNotNullTest(primaryKeys)));
            validItem.addElement(new TextElement(
                    MyBatis3FormattingUtilities.getParameterClause(primaryKey, "item.")));
            whereForeach.addElement(validItem);
            whenElement.addElement(whereForeach);
        } else {
            StringBuilder whereClause = new StringBuilder("where (");
            for (int i = 0; i < primaryKeys.size(); i++) {
                if (i > 0) {
                    whereClause.append(",");
                }
                whereClause.append(MyBatis3FormattingUtilities.getEscapedColumnName(primaryKeys.get(i)));
            }
            whereClause.append(") in ");
            whenElement.addElement(new TextElement(whereClause.toString()));

            StringBuilder primaryKeyValues = new StringBuilder("(");
            for (int i = 0; i < primaryKeys.size(); i++) {
                if (i > 0) {
                    primaryKeyValues.append(",");
                }
                primaryKeyValues.append(
                        MyBatis3FormattingUtilities.getParameterClause(primaryKeys.get(i), "item."));
            }
            primaryKeyValues.append(")");

            XmlElement whereForeach = createWhereForeach();
            XmlElement validItem = new XmlElement("if");
            validItem.addAttribute(new Attribute("test", buildPrimaryKeyNotNullTest(primaryKeys)));
            validItem.addElement(new TextElement(primaryKeyValues.toString()));
            whereForeach.addElement(validItem);
            whenElement.addElement(whereForeach);
        }

        chooseElement.addElement(whenElement);

        IntrospectedColumn firstPrimaryKey = primaryKeys.get(0);
        String primaryKeyName = MyBatis3FormattingUtilities.getEscapedColumnName(firstPrimaryKey);
        XmlElement otherwiseElement = new XmlElement("otherwise");
        otherwiseElement.addElement(new TextElement("update " + tableName + " set "
                + primaryKeyName + " = " + primaryKeyName + " where 1 = 0"));
        chooseElement.addElement(otherwiseElement);
        updateElement.addElement(chooseElement);
        document.getRootElement().addElement(updateElement);
    }

    private boolean canGenerateBatchUpdate(IntrospectedTable introspectedTable) {
        return introspectedTable.hasPrimaryKeyColumns() && !getUpdateColumns(introspectedTable).isEmpty();
    }

    private List<IntrospectedColumn> getUpdateColumns(IntrospectedTable introspectedTable) {
        return ListUtilities.removeGeneratedAlwaysColumns(introspectedTable.getNonPrimaryKeyColumns());
    }

    private void addHasUpdatesBinding(XmlElement updateElement, List<IntrospectedColumn> primaryKeys,
                                      List<IntrospectedColumn> updateColumns) {
        XmlElement initialBind = new XmlElement("bind");
        initialBind.addAttribute(new Attribute("name", "_hasBatchUpdates"));
        initialBind.addAttribute(new Attribute("value", "false"));
        updateElement.addElement(initialBind);

        XmlElement ifListExists = new XmlElement("if");
        ifListExists.addAttribute(new Attribute("test", "list != null"));
        XmlElement foreach = new XmlElement("foreach");
        foreach.addAttribute(new Attribute("collection", "list"));
        foreach.addAttribute(new Attribute("item", "item"));

        StringBuilder test = new StringBuilder(buildPrimaryKeyNotNullTest(primaryKeys)).append(" and (");
        for (int i = 0; i < updateColumns.size(); i++) {
            if (i > 0) {
                test.append(" or ");
            }
            test.append("item.").append(updateColumns.get(i).getJavaProperty()).append(" != null");
        }
        test.append(")");

        XmlElement ifHasUpdates = new XmlElement("if");
        ifHasUpdates.addAttribute(new Attribute("test", test.toString()));
        XmlElement markUpdates = new XmlElement("bind");
        markUpdates.addAttribute(new Attribute("name", "_hasBatchUpdates"));
        markUpdates.addAttribute(new Attribute("value", "true"));
        ifHasUpdates.addElement(markUpdates);
        foreach.addElement(ifHasUpdates);
        ifListExists.addElement(foreach);
        updateElement.addElement(ifListExists);
    }

    private XmlElement createWhereForeach() {
        XmlElement whereForeach = new XmlElement("foreach");
        whereForeach.addAttribute(new Attribute("collection", "list"));
        whereForeach.addAttribute(new Attribute("item", "item"));
        whereForeach.addAttribute(new Attribute("separator", ","));
        whereForeach.addAttribute(new Attribute("open", "("));
        whereForeach.addAttribute(new Attribute("close", ")"));
        return whereForeach;
    }

    private String buildPrimaryKeyNotNullTest(List<IntrospectedColumn> primaryKeys) {
        StringBuilder test = new StringBuilder("item != null");
        for (IntrospectedColumn primaryKey : primaryKeys) {
            test.append(" and item.").append(primaryKey.getJavaProperty()).append(" != null");
        }
        return test.toString();
    }

    private String buildEmptyInsertSql(String tableName, List<IntrospectedColumn> columns) {
        if (columns.isEmpty()) {
            return "insert into " + tableName + " select * from " + tableName + " where 1 = 0";
        }

        StringBuilder sql = new StringBuilder("insert into ").append(tableName).append(" (");
        StringBuilder values = new StringBuilder();
        for (int i = 0; i < columns.size(); i++) {
            if (i > 0) {
                sql.append(", ");
                values.append(", ");
            }
            sql.append(MyBatis3FormattingUtilities.getEscapedColumnName(columns.get(i)));
            values.append("null");
        }
        return sql.append(") select ").append(values).append(" where 1 = 0").toString();
    }
}
