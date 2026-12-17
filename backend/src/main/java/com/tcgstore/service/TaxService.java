package com.tcgstore.service;

import com.stripe.exception.StripeException;
import com.stripe.model.tax.Calculation;
import com.stripe.model.tax.Transaction;
import com.stripe.param.tax.CalculationCreateParams;
import com.stripe.param.tax.TransactionCreateFromCalculationParams;
import com.stripe.param.tax.TransactionCreateReversalParams;
import com.tcgstore.config.AppProperties;
import com.tcgstore.exception.ApiException;
import com.tcgstore.model.Address;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Sales tax via Stripe Tax. Before payment we ask Stripe what tax applies to this cart + shipping + destination;
 * after payment succeeds we turn that calculation into a tax transaction so it shows up in Stripe's tax reports.
 * Requires Stripe Tax to be enabled and your registrations/origin address set in the Stripe Dashboard.
 */
@Service
public class TaxService {
    private static final Logger log = LoggerFactory.getLogger(TaxService.class);

    public record Line(String reference, BigDecimal amount) {}
    public record Result(String calculationId, BigDecimal taxAmount) {}

    private final AppProperties props;
    public TaxService(AppProperties props) { this.props = props; }

    public Result calculate(List<Line> lines, BigDecimal shipping, Address to) {
        if (!props.tax().enabled()) return new Result(null, BigDecimal.ZERO);
        try {
            CalculationCreateParams.Builder b = CalculationCreateParams.builder().setCurrency("usd")
                    .setShippingCost(CalculationCreateParams.ShippingCost.builder().setAmount(cents(shipping)).build())
                    .setCustomerDetails(CalculationCreateParams.CustomerDetails.builder()
                            .setAddressSource(CalculationCreateParams.CustomerDetails.AddressSource.SHIPPING)
                            .setAddress(CalculationCreateParams.CustomerDetails.Address.builder()
                                    .setLine1(to.getLine1()).setLine2(to.getLine2()).setCity(to.getCity())
                                    .setState(to.getState()).setPostalCode(to.getPostalCode()).setCountry(to.getCountry()).build())
                            .build());
            for (Line l : lines) {
                b.addLineItem(CalculationCreateParams.LineItem.builder().setAmount(cents(l.amount())).setReference(l.reference())
                        .setTaxBehavior(CalculationCreateParams.LineItem.TaxBehavior.EXCLUSIVE).build());
            }
            Calculation c = Calculation.create(b.build());
            return new Result(c.getId(), BigDecimal.valueOf(c.getTaxAmountExclusive(), 2));
        } catch (StripeException e) {
            log.error("Stripe Tax calculation failed: {}", e.getMessage());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Could not calculate sales tax. Please try again.");
        }
    }

    /** Called after payment. Returns the tax transaction id (needed to reverse it on a refund), or null on failure.
     *  Never throws: a tax-reporting hiccup must not undo a paid order. */
    public String record(String calculationId, Long orderId) {
        if (calculationId == null) return null;
        try {
            return Transaction.createFromCalculation(TransactionCreateFromCalculationParams.builder()
                    .setCalculation(calculationId).setReference("order-" + orderId).build()).getId();
        } catch (Exception e) {
            log.error("Could not record tax transaction for order {}: {}", orderId, e.getMessage());
            return null;
        }
    }

    /** Reverses the sales tax of a fully refunded order in Stripe's tax reports. Partial refunds need a manual partial reversal. */
    public void reverseFull(String transactionId, Long orderId) {
        if (transactionId == null) return;
        try {
            Transaction.createReversal(TransactionCreateReversalParams.builder()
                    .setMode(TransactionCreateReversalParams.Mode.FULL)
                    .setOriginalTransaction(transactionId).setReference("refund-" + orderId).build());
        } catch (Exception e) {
            log.error("Could not reverse tax transaction for order {}: {}", orderId, e.getMessage());
        }
    }

    private static long cents(BigDecimal d) { return d.setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact(); }
}
