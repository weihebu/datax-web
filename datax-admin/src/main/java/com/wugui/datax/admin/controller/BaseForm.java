package com.wugui.datax.admin.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.wugui.datax.admin.util.PageUtils;
import com.wugui.datax.admin.util.SecurityValidator;
import com.wugui.datax.admin.util.ServletUtils;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.BooleanUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.math.NumberUtils;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 基础参数辅助类
 *
 * @author zhouhongfa@gz-yibo.com
 * @version 1.0
 * @since 2019/5/15
 */
@Slf4j
public class BaseForm {
    /**
     * 查询参数对象
     */
    protected Map<String, Object> values = new LinkedHashMap<>();

    /**
     * 当前页码
     */
    private Long current = 1L;

    /**
     * 页大小
     */
    private Long size = 10L;

    /**
     * 构造方法
     */
    public BaseForm() {
        try {
            HttpServletRequest request = ServletUtils.getRequest();
            if (request != null) {
                Enumeration<String> params = request.getParameterNames();
                while (params.hasMoreElements()) {
                    String name = params.nextElement();
                    String value = StringUtils.trimToEmpty(request.getParameter(name));
                    this.set(name, URLDecoder.decode(value, StandardCharsets.UTF_8));
                }
                this.parsePagingQueryParams();
            }
        } catch (Exception e) {
            log.error("BaseControlForm initialize parameters setting error", e);
        }
    }

    /**
     * 获取页码
     *
     * @return
     */
    public Long getPageNo() {
        String pageNum = Objects.toString(this.get("current"), "");
        if (StringUtils.isNotEmpty(pageNum) && NumberUtils.isCreatable(pageNum)) {
            this.current = Math.max(1L, Long.parseLong(pageNum));
        }
        return this.current;
    }

    /**
     * 获取页大小
     *
     * @return
     */
    public Long getPageSize() {
        String pageSize = Objects.toString(this.get("size"), "");

        if (StringUtils.isNotEmpty(pageSize) && NumberUtils.isCreatable(pageSize) && !"null".equalsIgnoreCase(pageSize)) {
            long parsed = Long.parseLong(pageSize);
            this.size = parsed <= 0 ? 10L : Math.min(parsed, SecurityValidator.MAX_PAGE_SIZE);
        }
        return this.size;
    }

    /**
     * 获得参数信息对象
     *
     * @return
     */
    public Map<String, Object> getParameters() {
        return values;
    }

    /**
     * 根据key获取values中的值
     *
     * @param name
     * @return
     */
    public Object get(String name) {
        if (values == null) {
            values = new LinkedHashMap<>();
            return null;
        }
        return this.values.get(name);
    }

    /**
     * 根据key获取values中String类型值
     *
     * @param key
     * @return String
     */
    public String getString(String key) {
        return Objects.toString(get(key), "");
    }

    /**
     * 获取排序字段
     *
     * @return
     */
    public String getSort() {
        return Objects.toString(this.values.get("sort"), "");
    }

    /**
     * 获取排序
     *
     * @return
     */
    public String getOrder() {
        return Objects.toString(this.values.get("order"), "");
    }

    /**
     * 获取排序
     *
     * @return
     */
    public String getOrderby() {
        return Objects.toString(this.values.get("orderby"), "");
    }

    /**
     * 解析出mybatis plus分页查询参数
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public Page getPlusPagingQueryEntity() {
        Page page = new Page();
        //如果无current，默认返回1000条数据
        page.setCurrent(this.getPageNo());
        page.setSize(this.getPageSize());
        if (this.get("ifCount") != null) {
            page.setSearchCount(BooleanUtils.toBoolean(this.getString("ifCount")));
        } else {
            //默认给true
            page.setSearchCount(true);
        }
        return page;
    }

    /**
     * 解析分页排序参数（pageHelper）
     */
    public void parsePagingQueryParams() {
        // 排序字段解析
        String orderBy = Objects.toString(this.get("orderby"), "").trim();
        String sortName = Objects.toString(this.get("sort"), "").trim();
        String sortOrder = Objects.toString(this.get("order"), "").trim().toLowerCase();

        if (StringUtils.isEmpty(orderBy) && StringUtils.isNotEmpty(sortName)) {
            if (!sortOrder.equals("asc") && !sortOrder.equals("desc")) {
                sortOrder = "asc";
            }
            this.set("orderby", sortName + " " + sortOrder);
        }
    }


    /**
     * 设置参数
     *
     * @param name  参数名称
     * @param value 参数值
     */
    public void set(String name, Object value) {
        if (value != null) {
            this.values.put(name, value);
        }
    }

    /**
     * 移除参数
     *
     * @param name
     */
    public void remove(String name) {
        this.values.remove(name);
    }

    /**
     * 清除所有参数
     */
    public void clear() {
        if (values != null) {
            values.clear();
        }
    }


    /**
     * 自定义查询组装
     *
     * @param map
     * @return
     */
    protected QueryWrapper<?> pageQueryWrapperCustom(Map<String, Object> map, QueryWrapper<?> queryWrapper) {
        // mybatis plus 分页相关的参数
        Map<String, Object> pageParams = PageUtils.filterPageParams(map);
        //过滤空值，分页查询相关的参数
        Map<String, Object> colQueryMap = PageUtils.filterColumnQueryParams(map);
        //排序 操作（白名单校验，防止 ORDER BY SQL 注入）
        pageParams.forEach((k, v) -> {
            switch (k) {
                case "ascs":
                    for (String col : SecurityValidator.validateSortColumns(
                            Objects.toString(v, ""), SecurityValidator.JOB_DATASOURCE_COLUMNS)) {
                        queryWrapper.orderByAsc(col);
                    }
                    break;
                case "descs":
                    for (String col : SecurityValidator.validateSortColumns(
                            Objects.toString(v, ""), SecurityValidator.JOB_DATASOURCE_COLUMNS)) {
                        queryWrapper.orderByDesc(col);
                    }
                    break;
            }
        });

        //遍历进行字段查询条件组装（白名单校验，防止任意列名 SQL 注入）
        colQueryMap.forEach((k, v) -> {
            String col = SecurityValidator.validateWhitelistedColumn(k, SecurityValidator.JOB_DATASOURCE_COLUMNS);
            if (col == null) {
                return;
            }
            switch (col) {
                case "datasource_name":
                    queryWrapper.like(col, v);
                    break;
                case "id":
                case "status":
                    String numStr = Objects.toString(v, "");
                    if (PageUtils.isLong(numStr)) {
                        queryWrapper.eq(col, Long.parseLong(numStr));
                    } else {
                        queryWrapper.eq(col, v);
                    }
                    break;
                default:
                    queryWrapper.eq(col, v);
            }
        });

        return queryWrapper;
    }

}