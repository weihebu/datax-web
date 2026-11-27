package com.wugui.datax.admin.tool.query;

import com.wugui.datatx.core.util.Constants;
import com.wugui.datax.admin.core.util.LocalCacheUtil;
import com.wugui.datax.admin.entity.JobDatasource;
import org.apache.hadoop.conf.Configuration;
import org.apache.hadoop.hbase.Cell;
import org.apache.hadoop.hbase.CellUtil;
import org.apache.hadoop.hbase.HBaseConfiguration;
import org.apache.hadoop.hbase.TableName;
import org.apache.hadoop.hbase.client.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class HBaseQueryTool {

    private static final Logger logger = LoggerFactory.getLogger(HBaseQueryTool.class);

    private final Configuration conf = HBaseConfiguration.create();
    private final ExecutorService pool = Executors.newScheduledThreadPool(2);
    private Connection connection = null;
    private Admin admin;
    private Table table;

    public HBaseQueryTool(JobDatasource jobDatasource) throws IOException {
        if (LocalCacheUtil.get(jobDatasource.getDatasourceName()) == null) {
            getDataSource(jobDatasource);
        } else {
            connection = (Connection) LocalCacheUtil.get(jobDatasource.getDatasourceName());
            if (connection == null || connection.isClosed()) {
                LocalCacheUtil.remove(jobDatasource.getDatasourceName());
                getDataSource(jobDatasource);
            }
        }
        LocalCacheUtil.set(jobDatasource.getDatasourceName(), connection, 4 * 60 * 60 * 1000);
    }

    private void getDataSource(JobDatasource jobDatasource) throws IOException {
        String[] zkAdress = jobDatasource.getZkAdress().split(Constants.SPLIT_SCOLON);
        conf.set("hbase.zookeeper.quorum", zkAdress[0]);
        if (zkAdress.length > 1) {
            conf.set("hbase.zookeeper.property.clientPort", zkAdress[1]);
        }
        connection = ConnectionFactory.createConnection(conf, pool);
        admin = connection.getAdmin();
    }

    // 关闭连接
    public void sourceClose() {
        try {
            if (admin != null) {
                admin.close();
            }
            if (table != null) {
                table.close();
            }
            if (null != connection) {
                connection.close();
            }
        } catch (IOException e) {
            logger.error("Failed to close HBase resources", e);
        }
    }

    /**
     * 测试是否连接成功
     *
     * @return
     * @throws IOException
     */
    public boolean dataSourceTest() throws IOException {
        try (Admin hbaseAdmin = connection.getAdmin()) {
            List<TableDescriptor> tableDescriptors = hbaseAdmin.listTableDescriptors();
            return tableDescriptors != null && !tableDescriptors.isEmpty();
        }
    }

    /**
     * 获取HBase表名称
     *
     * @return
     * @throws IOException
     */
    public List<String> getTableNames() throws IOException {
        List<String> list = new ArrayList<>();
        try (Admin hbaseAdmin = connection.getAdmin()) {
            TableName[] names = hbaseAdmin.listTableNames();
            for (TableName name : names) {
                list.add(name.getNameAsString());
            }
        }
        return list;
    }

    /**
     * 通过表名查询所有列族和列
     *
     * @param tableName
     * @return
     * @throws IOException
     */
    public List<String> getColumns(String tableName) throws IOException {
        List<String> list = new ArrayList<>();
        table = connection.getTable(TableName.valueOf(tableName));
        Scan scan = new Scan();
        scan.setLimit(1);
        try (ResultScanner scanner = table.getScanner(scan)) {
            Iterator<Result> it = scanner.iterator();
            if (it.hasNext()) {
                Result re = it.next();
                List<Cell> listCells = re.listCells();
                if (listCells != null) {
                    for (Cell cell : listCells) {
                        list.add(new String(CellUtil.cloneFamily(cell), StandardCharsets.UTF_8)
                                + ":" + new String(CellUtil.cloneQualifier(cell), StandardCharsets.UTF_8));
                    }
                }
            }
        }
        return list;
    }
}
