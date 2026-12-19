package io.github.brolka.paymentapp.transfer;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/transfers")
public class TransferController {

    private final TransferService transferService;

    public TransferController(TransferService transferService) {
        this.transferService = transferService;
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
}
