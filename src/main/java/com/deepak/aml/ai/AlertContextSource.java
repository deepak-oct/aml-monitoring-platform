package com.deepak.aml.ai;

import java.util.Optional;
import java.util.UUID;

public interface AlertContextSource {

    Optional<AlertContext> load(UUID alertId);
}
