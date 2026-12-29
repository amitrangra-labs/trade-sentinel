package com.amitrangralabs.tradesentinel.port;

import com.amitrangralabs.tradesentinel.domain.object.PaperState;

import java.util.Optional;

/**
 * Durable store for the forward paper-trading snapshot. The run loads state at startup and saves it
 * after advancing, so a track record builds up across days and process restarts. An empty result
 * means no run has started yet.
 */
public interface PaperStateStore {

    Optional<PaperState> load();

    void save(PaperState state);
}
