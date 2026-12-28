package com.amitrangralabs.tradesentinel.domain.object;

import java.time.LocalDate;

/** One day of the run: the decision taken, realized P&amp;L booked that day, and end-of-day equity. */
public record DailyOutcome(LocalDate date, Money equity, Money realizedPnlToday, Decision decision) {}
