package com.yubi.bond;

import java.time.LocalDate;

/**
 * Term-sheet description of a fixed-rate bullet bond. Rates are decimals (0.0725 = 7.25%).
 * Prices everywhere in the engine are quoted per 100 of face value.
 */
public record Bond(String id, double face, double couponRate, int frequency,
                   LocalDate issueDate, LocalDate maturityDate, DayCount dayCount) {

    public Bond {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("id is required");
        if (!Double.isFinite(face) || face <= 0) throw new IllegalArgumentException("face must be > 0");
        if (!Double.isFinite(couponRate) || couponRate < 0 || couponRate > 1)
            throw new IllegalArgumentException("couponRate must be within [0, 100%]");
        if (frequency != 1 && frequency != 2 && frequency != 4 && frequency != 12)
            throw new IllegalArgumentException("frequency must be 1, 2, 4 or 12");
        if (issueDate == null || maturityDate == null || dayCount == null)
            throw new IllegalArgumentException("dates and dayCount are required");
        if (!issueDate.isBefore(maturityDate))
            throw new IllegalArgumentException("issueDate must be before maturityDate");
    }
}
