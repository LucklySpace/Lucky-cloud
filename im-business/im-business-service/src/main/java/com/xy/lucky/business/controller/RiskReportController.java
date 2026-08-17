package com.xy.lucky.business.controller;

import com.xy.lucky.business.api.dto.risk.AppealSubmitRequest;
import com.xy.lucky.business.api.dto.risk.ReportSubmitRequest;
import com.xy.lucky.business.service.RiskReportService;
import com.xy.lucky.business.web.CurrentUserId;
import com.xy.lucky.rpc.api.risk.dto.RiskAppealReceipt;
import com.xy.lucky.rpc.api.risk.dto.RiskPunishmentView;
import com.xy.lucky.rpc.api.risk.dto.RiskReportReceipt;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.List;
import java.util.concurrent.Executor;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/risk")
@Tag(name = "risk-report", description = "用户举报与处罚申诉")
public class RiskReportController {

    private final RiskReportService reportService;

    @Qualifier("virtualThreadExecutor")
    private final Executor virtualThreadExecutor;

    @PostMapping("/reports")
    @Operation(summary = "提交举报", description = "服务端校验访问权并固化不可变证据快照")
    public Mono<RiskReportReceipt> submit(@CurrentUserId Long currentUserId,
                                          @Valid @RequestBody ReportSubmitRequest request) {
        return Mono.fromCallable(() -> reportService.submit(currentUserId, request))
                .subscribeOn(Schedulers.fromExecutor(virtualThreadExecutor));
    }

    @PostMapping("/appeals")
    @Operation(summary = "提交处罚申诉")
    public Mono<RiskAppealReceipt> appeal(@CurrentUserId Long currentUserId,
                                          @Valid @RequestBody AppealSubmitRequest request) {
        return Mono.fromCallable(() -> reportService.appeal(currentUserId, request))
                .subscribeOn(Schedulers.fromExecutor(virtualThreadExecutor));
    }

    @GetMapping("/punishments/mine")
    @Operation(summary = "查询本人当前生效的处罚", description = "供客户端「账号限制」页展示并发起申诉")
    public Mono<List<RiskPunishmentView>> myPunishments(@CurrentUserId Long currentUserId) {
        return Mono.fromCallable(() -> reportService.myPunishments(currentUserId))
                .subscribeOn(Schedulers.fromExecutor(virtualThreadExecutor));
    }
}
