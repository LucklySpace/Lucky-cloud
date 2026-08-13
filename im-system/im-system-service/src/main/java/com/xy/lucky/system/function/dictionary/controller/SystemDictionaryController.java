package com.xy.lucky.system.function.dictionary.controller;

import com.xy.lucky.system.framework.auth.RequirePermission;
import com.xy.lucky.system.function.dictionary.dto.DictionaryRequest;
import com.xy.lucky.system.function.dictionary.dto.DictionaryVo;
import com.xy.lucky.system.function.dictionary.service.SystemDictionaryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/system/dictionaries")
@Tag(name = "SystemDictionary", description = "数据字典管理")
@RequirePermission("system:dictionary")
public class SystemDictionaryController {

    private final SystemDictionaryService dictionaryService;

    @GetMapping("/types")
    @Operation(summary = "查询字典类型")
    public List<DictionaryVo.Type> listTypes(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @Min(0) @Max(1) Integer status) {
        return dictionaryService.listTypes(keyword, status);
    }

    @PostMapping("/types")
    @Operation(summary = "创建字典类型")
    public DictionaryVo.Type createType(@Valid @RequestBody DictionaryRequest.TypeSave request) {
        return dictionaryService.saveType(request);
    }

    @PutMapping("/types")
    @Operation(summary = "更新字典类型")
    public DictionaryVo.Type updateType(@Valid @RequestBody DictionaryRequest.TypeSave request) {
        return dictionaryService.saveType(request);
    }

    @DeleteMapping("/types/{typeId}")
    @Operation(summary = "删除字典类型")
    public Boolean deleteType(@PathVariable @NotNull @Positive Long typeId) {
        return dictionaryService.deleteType(typeId);
    }

    @GetMapping("/items")
    @Operation(summary = "查询字典项")
    public List<DictionaryVo.Item> listItems(
            @RequestParam @NotNull @Positive Long typeId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @Min(0) @Max(1) Integer status) {
        return dictionaryService.listItems(typeId, keyword, status);
    }

    @PostMapping("/items")
    @Operation(summary = "创建字典项")
    public DictionaryVo.Item createItem(@Valid @RequestBody DictionaryRequest.ItemSave request) {
        return dictionaryService.saveItem(request);
    }

    @PutMapping("/items")
    @Operation(summary = "更新字典项")
    public DictionaryVo.Item updateItem(@Valid @RequestBody DictionaryRequest.ItemSave request) {
        return dictionaryService.saveItem(request);
    }

    @DeleteMapping("/items/{itemId}")
    @Operation(summary = "删除字典项")
    public Boolean deleteItem(@PathVariable @NotNull @Positive Long itemId) {
        return dictionaryService.deleteItem(itemId);
    }
}
