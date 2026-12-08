package com.teng.app.gastosai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.teng.app.gastosai.config.JwtUtil;
import com.teng.app.gastosai.entity.Category;
import com.teng.app.gastosai.entity.User;
import com.teng.app.gastosai.repository.BudgetRepository;
import com.teng.app.gastosai.repository.CategoryRepository;
import com.teng.app.gastosai.repository.UserRepository;
import com.teng.app.gastosai.support.PostgresBackedTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class BudgetApiIntegrationTest extends PostgresBackedTest {

	@Autowired
	WebApplicationContext webApplicationContext;

	@Autowired
	UserRepository userRepository;

	@Autowired
	CategoryRepository categoryRepository;

	@Autowired
	BudgetRepository budgetRepository;

	@Autowired
	PasswordEncoder passwordEncoder;

	@Autowired
	JwtUtil jwtUtil;

	ObjectMapper objectMapper = new ObjectMapper();

	MockMvc mockMvc;
	String authHeader;
	Long categoryId;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
				.apply(springSecurity())
				.build();

		budgetRepository.deleteAll();
		categoryRepository.deleteAll();
		userRepository.deleteAll();

		User user = userRepository.save(User.builder()
				.name("Budget User")
				.email("budget@test.com")
				.password(passwordEncoder.encode("password"))
				.build());

		authHeader = "Bearer " + jwtUtil.generate(user.getEmail());

		Category cat = categoryRepository.save(Category.builder().name("Meal Plan").user(user).build());
		categoryId = cat.getId();
	}

	@Test
	void createBudget_returns201() throws Exception {
		mockMvc.perform(post("/budgets")
						.header("Authorization", authHeader)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"categoryId": %d, "month": "2026-06", "amountLimit": 5000.00}
								""".formatted(categoryId)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").isNumber())
				.andExpect(jsonPath("$.month").value("2026-06"))
				.andExpect(jsonPath("$.amountLimit").value(5000.00));
	}

	@Test
	void getBudgets_returnsCreatedBudget() throws Exception {
		mockMvc.perform(post("/budgets")
						.header("Authorization", authHeader)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"categoryId": %d, "month": "2026-07", "amountLimit": 3000.00}
								""".formatted(categoryId)))
				.andExpect(status().isCreated());

		mockMvc.perform(get("/budgets")
						.header("Authorization", authHeader)
						.param("month", "2026-07"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].month").value("2026-07"))
				.andExpect(jsonPath("$[0].amountLimit").value(3000.00));
	}

	@Test
	void updateBudget_updatesAmountLimit() throws Exception {
		MvcResult created = mockMvc.perform(post("/budgets")
						.header("Authorization", authHeader)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"categoryId": %d, "month": "2026-08", "amountLimit": 4000.00}
								""".formatted(categoryId)))
				.andExpect(status().isCreated())
				.andReturn();

		var node = objectMapper.readTree(created.getResponse().getContentAsString());
		long budgetId = node.get("id").asLong();

		mockMvc.perform(put("/budgets/" + budgetId)
						.header("Authorization", authHeader)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"categoryId": %d, "month": "2026-08", "amountLimit": 6000.00}
								""".formatted(categoryId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.amountLimit").value(6000.00));
	}

	@Test
	void deleteBudget_returns204() throws Exception {
		MvcResult created = mockMvc.perform(post("/budgets")
						.header("Authorization", authHeader)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"categoryId": %d, "month": "2026-09", "amountLimit": 2000.00}
								""".formatted(categoryId)))
				.andExpect(status().isCreated())
				.andReturn();

		var node = objectMapper.readTree(created.getResponse().getContentAsString());
		long budgetId = node.get("id").asLong();

		mockMvc.perform(delete("/budgets/" + budgetId)
						.header("Authorization", authHeader))
				.andExpect(status().isNoContent());

		assertThat(budgetRepository.findById(budgetId)).isEmpty();
	}

	@Test
	void getBudgetSummary_returnsCorrectStatus() throws Exception {
		mockMvc.perform(post("/budgets")
						.header("Authorization", authHeader)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"categoryId": %d, "month": "2030-12", "amountLimit": 1000.00}
								""".formatted(categoryId)))
				.andExpect(status().isCreated());

		mockMvc.perform(get("/budgets/summary")
						.header("Authorization", authHeader)
						.param("month", "2030-12"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.month").value("2030-12"))
				.andExpect(jsonPath("$.totalBudgeted").value(1000.00))
				.andExpect(jsonPath("$.percentUsed").value(0))
				.andExpect(jsonPath("$.items[0].status").value("ON_TRACK"));
	}

	@Test
	void getBudgetSummaryV2_carriesIntegerPercentUsed() throws Exception {
		mockMvc.perform(post("/budgets")
						.header("Authorization", authHeader)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"categoryId": %d, "month": "2030-12", "amountLimit": 1000.00}
								""".formatted(categoryId)))
				.andExpect(status().isCreated());
		mockMvc.perform(post("/expenses")
						.header("Authorization", authHeader)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"amount": 1125.00, "category": "Meal Plan", "date": "2030-12-05T12:00:00", "description": "Groceries"}
								"""))
				.andExpect(status().isCreated());

		MvcResult result = mockMvc.perform(get("/api/v2/budgets/summary")
						.header("Authorization", authHeader)
						.param("month", "2030-12"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalSpent").value(112500))
				.andReturn();

		var body = objectMapper.readTree(result.getResponse().getContentAsString());
		// 112.5% rounds half-up to 113; the per-category figure stays the decimal it always was.
		assertThat(body.path("percentUsed").isInt()).isTrue();
		assertThat(body.path("percentUsed").intValue()).isEqualTo(113);
		assertThat(body.path("items").get(0).path("percentUsed").decimalValue()).isEqualByComparingTo("112.5");
	}

	@Test
	void getBudgetSummary_invalidCalendarMonth_returns400() throws Exception {
		mockMvc.perform(get("/budgets/summary")
						.header("Authorization", authHeader)
						.param("month", "2026-13"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void getBudgetSummary_budgetedReflectsAmountLimit() throws Exception {
		mockMvc.perform(post("/budgets")
						.header("Authorization", authHeader)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"categoryId": %d, "month": "2031-03", "amountLimit": 7500.00}
								""".formatted(categoryId)))
				.andExpect(status().isCreated());

		mockMvc.perform(get("/budgets/summary")
						.header("Authorization", authHeader)
						.param("month", "2031-03"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalBudgeted").value(7500.00))
				.andExpect(jsonPath("$.items[0].budgeted").value(7500.00));
	}

	@Test
	void createBudget_invalidCalendarMonth_returns400() throws Exception {
		mockMvc.perform(post("/budgets")
						.header("Authorization", authHeader)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"categoryId": %d, "month": "2026-13", "amountLimit": 1000.00}
								""".formatted(categoryId)))
				.andExpect(status().isBadRequest());

		mockMvc.perform(post("/budgets")
						.header("Authorization", authHeader)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"categoryId": %d, "month": "2026-00", "amountLimit": 1000.00}
								""".formatted(categoryId)))
				.andExpect(status().isBadRequest());
	}

	@Test
	void createBudget_nonPositiveExchangeRate_returns400() throws Exception {
		mockMvc.perform(post("/budgets")
						.header("Authorization", authHeader)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"categoryId": %d, "month": "2026-06", "amountLimit": 100.00, "currency": "USD", "exchangeRate": 0}
								""".formatted(categoryId)))
				.andExpect(status().isBadRequest());
	}

	@Test
	void getBudgets_missingMonthParam_returns400() throws Exception {
		mockMvc.perform(get("/budgets")
						.header("Authorization", authHeader))
				.andExpect(status().isBadRequest());

		mockMvc.perform(get("/budgets/summary")
						.header("Authorization", authHeader))
				.andExpect(status().isBadRequest());
	}

	@Test
	void createBudget_duplicate_returns409() throws Exception {
		mockMvc.perform(post("/budgets")
						.header("Authorization", authHeader)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"categoryId": %d, "month": "2032-01", "amountLimit": 1000.00}
								""".formatted(categoryId)))
				.andExpect(status().isCreated());

		mockMvc.perform(post("/budgets")
						.header("Authorization", authHeader)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"categoryId": %d, "month": "2032-01", "amountLimit": 2000.00}
								""".formatted(categoryId)))
				.andExpect(status().isConflict());
	}

	@Test
	void createBudget_duplicateWithForce_overwrites() throws Exception {
		mockMvc.perform(post("/budgets")
						.header("Authorization", authHeader)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"categoryId": %d, "month": "2032-02", "amountLimit": 1000.00}
								""".formatted(categoryId)))
				.andExpect(status().isCreated());

		mockMvc.perform(post("/budgets")
						.param("force", "true")
						.header("Authorization", authHeader)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"categoryId": %d, "month": "2032-02", "amountLimit": 2000.00}
								""".formatted(categoryId)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.amountLimit").value(2000.00));

		mockMvc.perform(get("/budgets")
						.header("Authorization", authHeader)
						.param("month", "2032-02"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].amountLimit").value(2000.00));
	}

	@Test
	void getBudget_otherUser_returns404() throws Exception {
		MvcResult created = mockMvc.perform(post("/budgets")
						.header("Authorization", authHeader)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"categoryId": %d, "month": "2026-10", "amountLimit": 1500.00}
								""".formatted(categoryId)))
				.andExpect(status().isCreated())
				.andReturn();

		var node = objectMapper.readTree(created.getResponse().getContentAsString());
		long budgetId = node.get("id").asLong();

		User otherUser = userRepository.save(User.builder()
				.name("Other User")
				.email("other@test.com")
				.password(passwordEncoder.encode("password"))
				.build());
		String otherAuth = "Bearer " + jwtUtil.generate(otherUser.getEmail());

		mockMvc.perform(put("/budgets/" + budgetId)
						.header("Authorization", otherAuth)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"categoryId": %d, "month": "2026-10", "amountLimit": 9999.00}
								""".formatted(categoryId)))
				.andExpect(status().isNotFound());
	}

	// --- Unpaid bills on the v2 summary (TEN-587) ---

	private long createBill(String auth, String body) throws Exception {
		MvcResult created = mockMvc.perform(post("/recurring")
						.header("Authorization", auth)
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isCreated())
				.andReturn();
		return objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();
	}

	private long unpaidBills(String month) throws Exception {
		MvcResult result = mockMvc.perform(get("/api/v2/budgets/summary")
						.header("Authorization", authHeader)
						.param("month", month))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.unpaidBills").isNumber())
				.andReturn();
		return objectMapper.readTree(result.getResponse().getContentAsString()).path("unpaidBills").longValue();
	}

	/**
	 * December 2030 is not the current month, so the paid state is read for the month asked for.
	 * Another user's unpaid bill sits in the same database and must not be counted.
	 */
	@Test
	void getBudgetSummaryV2_unpaidBills_sumsTheMonthsUnpaidBills_andDropsOneMarkedPaid() throws Exception {
		long rent = createBill(authHeader, """
				{"name":"Rent","amount":5000.00,"categoryName":"Housing","frequency":"MONTHLY","dayOfMonth":5}
				""");
		createBill(authHeader, """
				{"name":"Internet","amount":280.00,"categoryName":"Utilities","frequency":"MONTHLY","dayOfMonth":20}
				""");
		User other = userRepository.save(User.builder()
				.name("Other User")
				.email("other-bills@test.com")
				.password(passwordEncoder.encode("password"))
				.build());
		createBill("Bearer " + jwtUtil.generate(other.getEmail()), """
				{"name":"Other Rent","amount":9999.00,"categoryName":"Housing","frequency":"MONTHLY","dayOfMonth":5}
				""");

		assertThat(unpaidBills("2030-12")).isEqualTo(528000L);

		mockMvc.perform(put("/api/v2/recurring/" + rent + "/payments/2030-12")
						.header("Authorization", authHeader))
				.andExpect(status().isNoContent());

		assertThat(unpaidBills("2030-12")).isEqualTo(28000L);
	}

	@Test
	void getBudgetSummaryV2_unpaidBills_countsABillPaidOnlyInAnotherMonth() throws Exception {
		long rent = createBill(authHeader, """
				{"name":"Rent","amount":5000.00,"categoryName":"Housing","frequency":"MONTHLY","dayOfMonth":5}
				""");

		mockMvc.perform(put("/api/v2/recurring/" + rent + "/payments/2030-11")
						.header("Authorization", authHeader))
				.andExpect(status().isNoContent());

		assertThat(unpaidBills("2030-12")).isEqualTo(500000L);
		assertThat(unpaidBills("2030-11")).isZero();
	}

	/** December 2030 has five Mondays: 2, 9, 16, 23 and 30. One mark covers all of them. */
	@Test
	void getBudgetSummaryV2_unpaidBills_aWeeklyBillMarkedPaidContributesNothing() throws Exception {
		long gym = createBill(authHeader, """
				{"name":"Gym","amount":150.00,"categoryName":"Health","frequency":"WEEKLY","dayOfWeek":1}
				""");

		assertThat(unpaidBills("2030-12")).isEqualTo(75000L);

		mockMvc.perform(put("/api/v2/recurring/" + gym + "/payments/2030-12")
						.header("Authorization", authHeader))
				.andExpect(status().isNoContent());

		assertThat(unpaidBills("2030-12")).isZero();
	}

	@Test
	void getBudgetSummaryV2_unpaidBills_isZeroNotNullWithNoBills() throws Exception {
		assertThat(unpaidBills("2030-12")).isZero();
	}

	@Test
	void getBudgetSummaryV2_invalidCalendarMonth_returns400() throws Exception {
		mockMvc.perform(get("/api/v2/budgets/summary")
						.header("Authorization", authHeader)
						.param("month", "2026-13"))
				.andExpect(status().isBadRequest());
	}
}
