package web.mvc.maju_back.subscription.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.subscription.dto.PaymentResponse;
import web.mvc.maju_back.subscription.repository.MemberPaymentRepository;

//결제 내역 조회 전용 => 상태를 바꾸지 않음
@Service
@RequiredArgsConstructor
public class PaymentService {

    private final MemberPaymentRepository memberPaymentRepository;

    //최근 순으로 전체 결제 내역 (페이징 없음)
    @Transactional(readOnly = true)
    public List<PaymentResponse> getPayments(Long memberId) {
        return memberPaymentRepository.findByMemberIdWithPayment(memberId).stream()
                .map(PaymentResponse::from)
                .toList();
    }
}
