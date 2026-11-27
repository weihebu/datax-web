package com.wugui.datax.admin.controller;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.wugui.datax.admin.core.api.R;
import com.wugui.datax.admin.entity.JobRegistry;
import com.wugui.datax.admin.service.JobRegistryService;
import com.wugui.datax.admin.util.PageUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.Objects;

/**
 * Created by jingwk on 2019/11/17
 */
@RestController
@RequestMapping("/api/jobRegistry")
@Tag(name = "执行器资源监控")
public class JobRegistryController extends BaseController {

    @Autowired
    private JobRegistryService jobRegistryService;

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
    public R<IPage<JobRegistry>> selectAll() {
        BaseForm baseForm = new BaseForm();
        return success(this.jobRegistryService.page(baseForm.getPlusPagingQueryEntity(), pageQueryWrapperCustom(baseForm.getParameters())));
    }

    /**
     * 自定义查询组装
     *
     * @param map
     * @return
     */
    protected QueryWrapper<JobRegistry> pageQueryWrapperCustom(Map<String, Object> map) {
        // mybatis plus 分页相关的参数
        Map<String, Object> pageHelperParams = PageUtils.filterPageParams(map);
        //过滤空值，分页查询相关的参数
        Map<String, Object> columnQueryMap = PageUtils.filterColumnQueryParams(map);

        QueryWrapper<JobRegistry> queryWrapper = new QueryWrapper<>();

        //排序 操作
        pageHelperParams.forEach((k, v) -> {
            switch (k) {
                case "ascs":
                    queryWrapper.orderByAsc(StrUtil.toUnderlineCase(Objects.toString(v, "")));
                    break;
                case "descs":
                    queryWrapper.orderByDesc(StrUtil.toUnderlineCase(Objects.toString(v, "")));
                    break;
            }
        });

        //遍历进行字段查询条件组装
        columnQueryMap.forEach((k, v) -> {
            switch (k) {
                case "datasourceName":
                    queryWrapper.like(StrUtil.toUnderlineCase(k), v);
                    break;
                case "id":
                    String idStr = Objects.toString(v, "");
                    if (cn.hutool.core.util.NumberUtil.isLong(idStr)) {
                        queryWrapper.eq(StrUtil.toUnderlineCase(k), Long.parseLong(idStr));
                    } else {
                        queryWrapper.eq(StrUtil.toUnderlineCase(k), v);
                    }
                    break;
                default:
                    queryWrapper.eq(StrUtil.toUnderlineCase(k), v);
            }
        });

        return queryWrapper;
    }
}
