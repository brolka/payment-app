package io.github.brolka.paymentapp.transfer;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TransferHistoryService {

    private final TransferRepository transferRepository;

    public TransferHistoryService(TransferRepository transferRepository) {
        this.transferRepository = transferRepository;
    }

    @Transactional(readOnly = true)
    public Page<TransferHistoryItemDto> getTransferHistory(Long userId, int page, int size) {
        Pageable pageable = PageRequest.of(page, size);

        Page<Transfer> transfers = transferRepository.findHistoryByUserId(userId, pageable);

        return transfers.map(transfer -> TransferHistoryItemDto.from(transfer, userId));
    }
}
