package com.wugui.datax.admin.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.wugui.datax.admin.core.api.R;
import com.wugui.datax.admin.entity.JobDatasource;
import com.wugui.datax.admin.service.JobDatasourceService;
import com.wugui.datax.admin.tool.query.DatasourcePoolManager;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.io.Serializable;
import java.util.List;

/**
 * jdbc数据源配置控制器层
 *
 * @author zhouhongfa@gz-yibo.com
 * @version v1.0
 * @since 2019-07-30
 */
@RestController
@RequestMapping("/api/jobJdbcDatasource")
@Tag(name = "jdbc数据源配置接口")
public class JobDatasourceController extends BaseController {
    /**
     * 服务对象
     */
    @Autowired
    private JobDatasourceService jobJdbcDatasourceService;

    @Autowired
    private DatasourcePoolManager datasourcePoolManager;

    /**
     * 分页查询所有数据
     *
     * @return 所有数据
     */
    @GetMapping
    @Operation(summary = "分页查询所有数据")
    @Parameters({
            @Parameter(in = ParameterIn.QUERY, name = "current", description = "当前页", example = "1", required = true),
            @Parameter(in = ParameterIn.QUERY, name = "size", description = "一页大小", example = "10", required = true),
            @Parameter(in = ParameterIn.QUERY, name = "ifCount", description = "是否查询总数", example = "true"),
            @Parameter(in = ParameterIn.QUERY, name = "ascs", description = "升序字段，多个用逗号分隔"),
            @Parameter(in = ParameterIn.QUERY, name = "descs", description = "降序字段，多个用逗号分隔")
    })
    @SuppressWarnings("unchecked")
    public R<IPage<JobDatasource>> selectAll() {
        BaseForm form = new BaseForm();
        QueryWrapper<JobDatasource> query = (QueryWrapper<JobDatasource>) form.pageQueryWrapperCustom(form.getParameters(), new QueryWrapper<JobDatasource>());
        return success(jobJdbcDatasourceService.page(form.getPlusPagingQueryEntity(), query));
    }

    /**
     * 获取所有数据源
     * @return
     */
    @Operation(summary = "获取所有数据源")
    @GetMapping("/all")
    public R<List<JobDatasource>> selectAllDatasource() {
        return success(this.jobJdbcDatasourceService.selectAllDatasource());
    }

    /**
     * 通过主键查询单条数据
     *
     * @param id 主键
     * @return 单条数据
     */
    @Operation(summary = "通过主键查询单条数据")
    @GetMapping("/{id}")
    public R<JobDatasource> selectOne(@PathVariable("id") Serializable id) {
        return success(this.jobJdbcDatasourceService.getById(id));
    }

    /**
     * 新增数据
     *
     * @param entity 实体对象
     * @return 新增结果
     */
    @Operation(summary = "新增数据")
    @PostMapping
    public R<Boolean> insert(@RequestBody JobDatasource entity) {
        validateJdbcUrlIfNeeded(entity);
        return success(this.jobJdbcDatasourceService.save(entity));
    }

    /**
     * 修改数据
     *
     * @param entity 实体对象
     * @return 修改结果
     */
    @PutMapping
    @Operation(summary = "修改数据")
    public R<Boolean> update(@RequestBody JobDatasource entity) {
        validateJdbcUrlIfNeeded(entity);
        JobDatasource d = jobJdbcDatasourceService.getById(entity.getId());
        if (d != null && null != d.getJdbcUsername() && d.getJdbcUsername().equals(entity.getJdbcUsername())) {
            entity.setJdbcUsername(null);
        }
        if (d != null && null != entity.getJdbcPassword() && entity.getJdbcPassword().equals(d.getJdbcPassword())) {
            entity.setJdbcPassword(null);
        }
        boolean updated = this.jobJdbcDatasourceService.updateById(entity);
        datasourcePoolManager.evictDatasource(entity.getId());
        return success(updated);
    }

    /**
     * 删除数据
     *
     * @param idList 主键结合
     * @return 删除结果
     */
    @DeleteMapping
    @Operation(summary = "删除数据")
    public R<Boolean> delete(@RequestParam("idList") List<Long> idList) {
        boolean removed = this.jobJdbcDatasourceService.removeByIds(idList);
        if (idList != null) {
            idList.forEach(datasourcePoolManager::evictDatasource);
        }
        return success(removed);
    }

    /**
     * 测试数据源
     * @param jobJdbcDatasource
     * @return
     */
    @PostMapping("/test")
    @Operation(summary = "测试数据")
    public R<Boolean> dataSourceTest(@RequestBody JobDatasource jobJdbcDatasource) throws IOException {
        validateJdbcUrlIfNeeded(jobJdbcDatasource);
        return success(jobJdbcDatasourceService.dataSourceTest(jobJdbcDatasource));
    }

    private void validateJdbcUrlIfNeeded(JobDatasource ds) {
        if (ds == null) {
            return;
        }
        if (!com.wugui.datax.admin.util.JdbcConstants.MONGODB.equals(ds.getDatasource())
                && org.apache.commons.lang3.StringUtils.isNotBlank(ds.getJdbcUrl())) {
            com.wugui.datax.admin.util.SecurityValidator.validateJdbcUrl(ds.getJdbcUrl());
        }
    }
}