package com.interview.coach.controller;

import com.interview.coach.common.Result;
import com.interview.coach.entity.JobPosition;
import com.interview.coach.service.JobPositionService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/position")
@RequiredArgsConstructor
@CrossOrigin
public class JobPositionController {

    private final JobPositionService jobPositionService;

    @GetMapping("/list")
    public Result<List<JobPosition>> getAllPositions() {
        return Result.success(jobPositionService.getAllPositions());
    }

    @GetMapping("/{id}")
    public Result<JobPosition> getPosition(@PathVariable Long id) {
        return Result.success(jobPositionService.getById(id));
    }
}