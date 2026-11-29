package com.pokerclock.controller;

import com.pokerclock.common.api.R;
import com.pokerclock.model.dto.BlindStructureSaveRequest;
import com.pokerclock.model.vo.BlindStructureVO;
import com.pokerclock.service.StructureService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

@RestController
@RequestMapping("/api/structures")
public class StructureController {

    private final StructureService structureService;

    public StructureController(StructureService structureService) {
        this.structureService = structureService;
    }

    @GetMapping
    public R<List<BlindStructureVO>> list() {
        return R.ok(structureService.list());
    }

    @GetMapping("/{id}")
    public R<BlindStructureVO> get(@PathVariable Long id) {
        return R.ok(structureService.get(id));
    }

    @PostMapping
    public R<BlindStructureVO> create(@Valid @RequestBody BlindStructureSaveRequest request) {
        return R.ok(structureService.create(request));
    }

    @PutMapping("/{id}")
    public R<BlindStructureVO> update(@PathVariable Long id,
                                      @Valid @RequestBody BlindStructureSaveRequest request) {
        return R.ok(structureService.update(id, request));
    }

    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        structureService.delete(id);
        return R.ok();
    }

    @PostMapping("/{id}/clone")
    public R<BlindStructureVO> clone(@PathVariable Long id) {
        return R.ok(structureService.clone(id));
    }
}
