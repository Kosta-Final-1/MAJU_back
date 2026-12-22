package web.mvc.maju_back.subscription.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import web.mvc.maju_back.subscription.dto.SubscriptionProductResponse;
import web.mvc.maju_back.subscription.repository.SubscriptionProductRepository;

import java.util.List;

@Service
@RequiredArgsConstructor
public class SubscriptionProductServiceImpl implements SubscriptionProductService {

    private final SubscriptionProductRepository subscriptionProductRepository;

    //등록한 순서(id)대로 보여준다.
    @Override
    @Transactional(readOnly = true)
    public List<SubscriptionProductResponse> getProducts() {
        return subscriptionProductRepository.findAll(Sort.by("id")).stream()
                .map(s -> SubscriptionProductResponse.from(s))
                .toList();
    }
}
