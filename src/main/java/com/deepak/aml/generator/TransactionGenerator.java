package com.deepak.aml.generator;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.deepak.aml.domain.Direction;
import com.deepak.aml.domain.Scenario;
import com.deepak.aml.domain.TransactionEvent;

/**
 * Produces synthetic transactions: mostly normal traffic with a small share of
 * injected suspicious patterns. All randomness comes from the Random passed in,
 * so a given seed always gives the same output (useful for tests and demos).
 */
@Component
public class TransactionGenerator {

    private static final List<String> COMMON_COUNTRIES =
            List.of("SE", "SE", "SE", "DE", "FI", "NO", "DK", "NL");

    private final SyntheticAccountPool pool;
    private final List<String> highRiskCountries;

    public TransactionGenerator(
            SyntheticAccountPool pool,
            @Value("${aml.generator.high-risk-countries:IR,KP,MM}") List<String> highRiskCountries) {
        this.pool = pool;
        this.highRiskCountries = highRiskCountries;
    }

    /** Generates at least {@code minEvents} events (a scenario can add a few extra). */
    public List<TransactionEvent> generate(int minEvents, Random rnd, Instant now) {
        List<TransactionEvent> out = new ArrayList<>();
        while (out.size() < minEvents) {
            out.addAll(generateScenario(pickScenario(rnd), rnd, now));
        }
        return out;
    }

    public List<TransactionEvent> generateScenario(Scenario scenario, Random rnd, Instant now) {
        return switch (scenario) {
            case NORMAL -> List.of(normal(rnd, now));
            case STRUCTURING -> structuring(rnd, now);
            case RAPID_MOVEMENT -> rapidMovement(rnd, now);
            case HIGH_RISK_COUNTRY -> List.of(highRiskCountry(rnd, now));
            case VOLUME_SPIKE -> List.of(volumeSpike(rnd, now));
        };
    }

    private Scenario pickScenario(Random rnd) {
        double r = rnd.nextDouble();
        if (r < 0.970) return Scenario.NORMAL;
        if (r < 0.975) return Scenario.STRUCTURING;
        if (r < 0.985) return Scenario.RAPID_MOVEMENT;
        if (r < 0.995) return Scenario.HIGH_RISK_COUNTRY;
        return Scenario.VOLUME_SPIKE;
    }

    // ---- scenarios ----

    private TransactionEvent normal(Random rnd, Instant now) {
        SyntheticAccount a = pickAccount(rnd);
        String country = pick(COMMON_COUNTRIES, rnd);
        BigDecimal amount = money(20 + rnd.nextDouble() * rnd.nextDouble() * 5000);
        Direction dir = rnd.nextBoolean() ? Direction.IN : Direction.OUT;
        return event(rnd, a, externalIban(rnd, country), country, amount, dir, now, Scenario.NORMAL);
    }

    /** 8-12 transfers of 9,000-9,900 within a few hours, just under a 10,000 threshold. */
    private List<TransactionEvent> structuring(Random rnd, Instant now) {
        SyntheticAccount a = pickAccount(rnd);
        Direction dir = rnd.nextBoolean() ? Direction.IN : Direction.OUT;
        String country = pick(COMMON_COUNTRIES, rnd);
        String cp1 = externalIban(rnd, country);
        String cp2 = externalIban(rnd, country);
        int n = 8 + rnd.nextInt(5);
        List<TransactionEvent> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            BigDecimal amount = money(9000 + rnd.nextDouble() * 900);
            Instant at = now.minus(Duration.ofMinutes(i * 20L));
            out.add(event(rnd, a, rnd.nextBoolean() ? cp1 : cp2, country, amount, dir, at,
                    Scenario.STRUCTURING));
        }
        return out;
    }

    /** Large amount in, then 97-99.5% of it out to someone else minutes later. */
    private List<TransactionEvent> rapidMovement(Random rnd, Instant now) {
        SyntheticAccount a = pickAccount(rnd);
        BigDecimal in = money(20000 + rnd.nextDouble() * 80000);
        BigDecimal out = in.multiply(BigDecimal.valueOf(0.97 + rnd.nextDouble() * 0.025))
                .setScale(2, RoundingMode.HALF_UP);
        String inCountry = pick(COMMON_COUNTRIES, rnd);
        String outCountry = pick(COMMON_COUNTRIES, rnd);
        return List.of(
                event(rnd, a, externalIban(rnd, inCountry), inCountry, in, Direction.IN,
                        now.minus(Duration.ofMinutes(10)), Scenario.RAPID_MOVEMENT),
                event(rnd, a, externalIban(rnd, outCountry), outCountry, out, Direction.OUT,
                        now, Scenario.RAPID_MOVEMENT));
    }

    private TransactionEvent highRiskCountry(Random rnd, Instant now) {
        SyntheticAccount a = pickAccount(rnd);
        String country = pick(highRiskCountries, rnd);
        BigDecimal amount = money(500 + rnd.nextDouble() * 14500);
        return event(rnd, a, externalIban(rnd, country), country, amount, Direction.OUT, now,
                Scenario.HIGH_RISK_COUNTRY);
    }

    private TransactionEvent volumeSpike(Random rnd, Instant now) {
        SyntheticAccount a = pickAccount(rnd);
        String country = pick(COMMON_COUNTRIES, rnd);
        BigDecimal amount = money(60000 + rnd.nextDouble() * 140000);
        return event(rnd, a, externalIban(rnd, country), country, amount, Direction.OUT, now,
                Scenario.VOLUME_SPIKE);
    }

    // ---- helpers ----

    private TransactionEvent event(Random rnd, SyntheticAccount a, String counterparty,
            String counterpartyCountry, BigDecimal amount, Direction dir, Instant at, Scenario s) {
        UUID id = new UUID(rnd.nextLong(), rnd.nextLong());
        return new TransactionEvent(id, a.iban(), counterparty, counterpartyCountry, amount,
                a.currency(), dir, at, s);
    }

    private SyntheticAccount pickAccount(Random rnd) {
        return pool.accounts().get(rnd.nextInt(pool.accounts().size()));
    }

    private static <T> T pick(List<T> list, Random rnd) {
        return list.get(rnd.nextInt(list.size()));
    }

    private static BigDecimal money(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }

    private static String externalIban(Random rnd, String country) {
        return country + SyntheticAccountPool.digits(rnd, 2) + SyntheticAccountPool.digits(rnd, 16);
    }
}
