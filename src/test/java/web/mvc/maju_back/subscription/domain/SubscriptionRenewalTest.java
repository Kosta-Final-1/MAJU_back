package web.mvc.maju_back.subscription.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.subscription.domain.constant.SubscriptionStatus;

class SubscriptionRenewalTest {

    private Subscription subscription;

    @BeforeEach
    void setUp() {
        var product = mock(SubscriptionProduct.class);
        when(product.getPeriodMonths()).thenReturn(1);
        subscription = Subscription.createPending(mock(Member.class), product);
        subscription.activateFirstPayment(Instant.parse("2027-01-31T03:00:00Z"));
    }

    @Test
    void keepsStartDayAfterShortMonth() {
        assertEquals(kstMidnight("2027-02-28"), subscription.getCurrentPeriodEnd());
        subscription.renew();
        assertEquals(kstMidnight("2027-03-31"), subscription.getCurrentPeriodEnd());
        subscription.renew();
        assertEquals(kstMidnight("2027-04-30"), subscription.getCurrentPeriodEnd());
    }

    @Test
    void thirdFailureIsFinal() {
        var now = Instant.parse("2027-03-01T00:00:00Z");
        assertFalse(subscription.recordRenewalFailure(now));
        assertFalse(subscription.recordRenewalFailure(now));
        assertTrue(subscription.recordRenewalFailure(now));
        assertEquals(SubscriptionStatus.PAST_DUE, subscription.getStatus());
        assertEquals(kstMidnight("2027-03-02"), subscription.getNextBillingAt());
    }

    @Test
    void canceledSubscriptionExpiresAfterLastDay() {
        subscription.scheduleCancel();
        assertFalse(subscription.isCancelDue(kstMidnight("2027-02-28")));
        assertTrue(subscription.isCancelDue(kstMidnight("2027-03-01")));
    }

    private Instant kstMidnight(String date) {
        return Instant.parse(date + "T00:00:00+09:00");
    }
}
