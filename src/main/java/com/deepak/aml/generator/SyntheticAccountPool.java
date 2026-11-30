package com.deepak.aml.generator;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * A fixed, reproducible set of fake accounts. The same pool is used to seed the
 * database and to generate transactions, so every event refers to a known account.
 */
@Component
public class SyntheticAccountPool {

    private static final long POOL_SEED = 42L;

    private final List<SyntheticAccount> accounts;

    public SyntheticAccountPool(@Value("${aml.generator.pool-size:50}") int size) {
        Random rnd = new Random(POOL_SEED);
        List<SyntheticAccount> list = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            String iban = "SE" + digits(rnd, 2) + digits(rnd, 14) + String.format("%04d", i);
            list.add(new SyntheticAccount(iban, String.format("Synthetic Customer %03d", i + 1), "SE", "SEK"));
        }
        this.accounts = List.copyOf(list);
    }

    public List<SyntheticAccount> accounts() {
        return accounts;
    }

    static String digits(Random rnd, int n) {
        StringBuilder sb = new StringBuilder(n);
        for (int i = 0; i < n; i++) {
            sb.append(rnd.nextInt(10));
        }
        return sb.toString();
    }
}
