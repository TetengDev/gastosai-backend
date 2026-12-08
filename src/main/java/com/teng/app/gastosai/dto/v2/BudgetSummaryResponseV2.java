package com.teng.app.gastosai.dto.v2;

import com.teng.app.gastosai.dto.BudgetSummaryResponse;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.List;

/** {@link BudgetSummaryResponse} with the money fields as integer centavos. */
public record BudgetSummaryResponseV2(
		String month,
		List<BudgetSummaryItemV2> items,
		Long totalBudgeted,
		Long totalSpent,
		Long safeToSpend,
		Long dailyAllowance,
		@Schema(description = "Total spent as a whole-number percentage of total budgeted, rounded half-up. "
				+ "May exceed 100, and saturates at the int limit. 0 when nothing is budgeted, which reads the "
				+ "same as nothing spent, so check totalBudgeted > 0 before showing it.")
		int percentUsed,
		@Schema(description = "Base-currency total of this month's bill occurrences for active bills not marked "
				+ "paid for this month, in centavos. A weekly bill marked paid counts as paid for every occurrence. "
				+ "0 when nothing is unpaid, never null.")
		long unpaidBills
) {

	/** {@code unpaidBills} is the base-currency decimal total; it is converted to centavos here, once. */
	public static BudgetSummaryResponseV2 from(BudgetSummaryResponse v1, BigDecimal unpaidBills) {
		return new BudgetSummaryResponseV2(
				v1.month(),
				v1.items() == null ? null : v1.items().stream().map(BudgetSummaryItemV2::from).toList(),
				Money.toCentavos(v1.totalBudgeted()),
				Money.toCentavos(v1.totalSpent()),
				Money.toCentavos(v1.safeToSpend()),
				Money.toCentavos(v1.dailyAllowance()),
				v1.percentUsed(),
				Money.toCentavos(unpaidBills));
	}
}
