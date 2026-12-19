package io.github.brolka.paymentapp.transfer;

import io.github.brolka.paymentapp.common.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/transfers")
public class TransferController {

    private final TransferService transferService;
    private final TransferHistoryService transferHistoryService;

    public TransferController(TransferService transferService, TransferHistoryService transferHistoryService) {
        this.transferService = transferService;
        this.transferHistoryService = transferHistoryService;
    }

    @PostMapping
    public ResponseEntity<TransferResponseDto> sendTransfer(@AuthenticationPrincipal Jwt jwt, @RequestHeader("Idempotency-Key") String idempotencyKey, @Valid @RequestBody TransferRequestDto requestDto) {
        Long userId = Long.valueOf(jwt.getSubject());
        TransferCommand transferCommand = new TransferCommand(userId, idempotencyKey, requestDto.receiverPhone(), requestDto.amount(), requestDto.currency(), requestDto.title());

        TransferResult transferResult = transferService.sendTransfer(transferCommand);

        HttpStatus status = transferResult.newTransfer() ? HttpStatus.CREATED : HttpStatus.OK;
        TransferResponseDto response = TransferResponseDto.from(transferResult.transfer());

        return ResponseEntity.status(status).body(response);
    }

    @GetMapping
    public PageResponse<TransferHistoryItemDto> getTransferHistory(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "0") @Min(0) int page, @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        Long userId = Long.valueOf(jwt.getSubject());

        Page<TransferHistoryItemDto> history = transferHistoryService.getTransferHistory(userId, page, size);

        return PageResponse.from(history);
    }
}
