package com.ivy.legacy.domain.deprecated.logic

import androidx.compose.ui.graphics.Color
import com.ivy.base.model.LoanRecordType
import com.ivy.base.time.TimeProvider
import com.ivy.data.model.AccountId
import com.ivy.data.model.Category
import com.ivy.data.model.CategoryId
import com.ivy.data.model.Expense
import com.ivy.data.model.Income
import com.ivy.data.model.LoanType
import com.ivy.data.model.Transaction
import com.ivy.data.model.primitive.AssetCode
import com.ivy.data.model.primitive.ColorInt
import com.ivy.data.model.primitive.IconAsset
import com.ivy.data.model.primitive.NotBlankTrimmedString
import com.ivy.data.repository.AccountRepository
import com.ivy.data.repository.CategoryRepository
import com.ivy.data.repository.TransactionRepository
import com.ivy.data.repository.mapper.TransactionMapper
import com.ivy.legacy.datamodel.Account
import com.ivy.legacy.datamodel.Loan
import com.ivy.legacy.domain.deprecated.logic.loantrasactions.LoanTransactionTitles
import com.ivy.legacy.domain.deprecated.logic.loantrasactions.LoanTransactionsCore
import com.ivy.wallet.domain.deprecated.logic.loantrasactions.LTLoanMapper
import com.ivy.wallet.domain.deprecated.logic.loantrasactions.LTLoanRecordMapper
import com.ivy.wallet.domain.deprecated.logic.model.CreateLoanData
import com.ivy.wallet.domain.deprecated.logic.model.CreateLoanRecordData
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

class LoanTransactionsTest {
    private val bankAccountId = UUID.randomUUID()
    private val saved = mutableListOf<Transaction>()

    private lateinit var loanMapper: LTLoanMapper
    private lateinit var recordMapper: LTLoanRecordMapper

    @Before
    fun setup() {
        saved.clear()

        val accountRepository = mockk<AccountRepository>()
        coEvery { accountRepository.findById(AccountId(bankAccountId)) } returns
                com.ivy.data.model.Account(
                    id = AccountId(bankAccountId),
                    name = NotBlankTrimmedString.unsafe("HDFC"),
                    asset = AssetCode.unsafe("INR"),
                    color = ColorInt(0),
                    icon = null,
                    includeInBalance = true,
                    orderNum = 0.0
                )

        val categoryRepository = mockk<CategoryRepository>()
        coEvery { categoryRepository.findAll() } returns listOf(
            Category(
                name = NotBlankTrimmedString.unsafe("Loans"),
                color = ColorInt(0),
                icon = IconAsset.unsafe("loan"),
                id = CategoryId(UUID.randomUUID()),
                orderNum = 0.0,
            )
        )

        val transactionRepository = mockk<TransactionRepository>(relaxed = true)
        coEvery { transactionRepository.save(any()) } coAnswers {
            saved.add(firstArg())
            Unit
        }

        val timeProvider = mockk<TimeProvider>()
        every { timeProvider.utcNow() } returns Instant.EPOCH

        val core = LoanTransactionsCore(
            categoryRepository = categoryRepository,
            transactionDao = mockk(relaxed = true),
            ivyContext = mockk(relaxed = true),
            loanRecordDao = mockk(relaxed = true),
            loanDao = mockk(relaxed = true),
            settingsDao = mockk(relaxed = true),
            accountsDao = mockk(relaxed = true),
            exchangeRatesLogic = mockk(relaxed = true),
            transactionRepo = transactionRepository,
            transactionMapper = TransactionMapper(accountRepository),
            writeLoanRecordDao = mockk(relaxed = true),
            writeLoanDao = mockk(relaxed = true),
            timeProvider = timeProvider
        )
        loanMapper = LTLoanMapper(core)
        recordMapper = LTLoanRecordMapper(core)
    }

    private fun bankAccount() = Account(
        name = "HDFC",
        color = 0,
        currency = "INR",
        id = bankAccountId
    )

    private fun loanData(type: LoanType, note: String?) = CreateLoanData(
        name = "Ravi",
        amount = 500.0,
        type = type,
        color = Color.Blue,
        icon = null,
        account = bankAccount(),
        note = note,
        createLoanTransaction = true,
        dateTime = LocalDateTime.of(2027, 1, 5, 10, 0)
    )

    private fun loan(type: LoanType) = Loan(
        name = "Ravi",
        amount = 500.0,
        type = type,
        accountId = bankAccountId
    )

    private fun recordData(note: String?, type: LoanRecordType = LoanRecordType.DECREASE) =
        CreateLoanRecordData(
            note = note,
            amount = 100.0,
            dateTime = Instant.EPOCH,
            account = bankAccount(),
            createLoanRecordTransaction = true,
            loanRecordType = type
        )

    // region titles
    @Test
    fun `title formats all four cases`() {
        LoanTransactionTitles.title(LoanType.LEND, false, "X", "desc") shouldBe "Lent to X: desc"
        LoanTransactionTitles.title(LoanType.BORROW, false, "X", "desc") shouldBe "Borrowed from X: desc"
        LoanTransactionTitles.title(LoanType.LEND, true, "X", "desc") shouldBe "Repaid by X: desc"
        LoanTransactionTitles.title(LoanType.BORROW, true, "X", "desc") shouldBe "Paid back to X: desc"
    }

    @Test
    fun `title omits the description separator when blank or null`() {
        LoanTransactionTitles.title(LoanType.LEND, false, "X", null) shouldBe "Lent to X"
        LoanTransactionTitles.title(LoanType.BORROW, false, "X", "  ") shouldBe "Borrowed from X"
        LoanTransactionTitles.title(LoanType.LEND, true, "X", "") shouldBe "Repaid by X"
    }
    // endregion

    // region linked loan transactions
    @Test
    fun `money lent creates an excluded expense on the bank account`() = runTest {
        loanMapper.createAssociatedLoanTransaction(loanData(LoanType.LEND, "for rent"), UUID.randomUUID())

        saved.size shouldBe 1
        val trn = saved.single().shouldBeInstanceOf<Expense>()
        trn.title?.value shouldBe "Lent to Ravi: for rent"
        trn.account.value shouldBe bankAccountId
        trn.value.amount.value shouldBe 500.0
        trn.metadata.excludeFromReports shouldBe true
    }

    @Test
    fun `money borrowed creates an excluded income on the bank account`() = runTest {
        loanMapper.createAssociatedLoanTransaction(loanData(LoanType.BORROW, "for rent"), UUID.randomUUID())

        val trn = saved.single().shouldBeInstanceOf<Income>()
        trn.title?.value shouldBe "Borrowed from Ravi: for rent"
        trn.metadata.excludeFromReports shouldBe true
    }

    @Test
    fun `empty description gives a title without separator`() = runTest {
        loanMapper.createAssociatedLoanTransaction(loanData(LoanType.LEND, null), UUID.randomUUID())

        saved.single().title?.value shouldBe "Lent to Ravi"
    }

    @Test
    fun `loan transaction is not created when disabled`() = runTest {
        val data = loanData(LoanType.LEND, "x").copy(createLoanTransaction = false)

        loanMapper.createAssociatedLoanTransaction(data, UUID.randomUUID())

        saved.size shouldBe 0
    }
    // endregion

    // region linked repayments
    @Test
    fun `repayment of a lent loan creates an excluded income`() = runTest {
        recordMapper.createAssociatedLoanRecordTransaction(
            loan = loan(LoanType.LEND),
            loanRecordId = UUID.randomUUID(),
            data = recordData("installment 1")
        )

        val trn = saved.single().shouldBeInstanceOf<Income>()
        trn.title?.value shouldBe "Repaid by Ravi: installment 1"
        trn.value.amount.value shouldBe 100.0
        trn.metadata.excludeFromReports shouldBe true
    }

    @Test
    fun `repayment of a borrowed loan creates an excluded expense`() = runTest {
        recordMapper.createAssociatedLoanRecordTransaction(
            loan = loan(LoanType.BORROW),
            loanRecordId = UUID.randomUUID(),
            data = recordData("installment 2")
        )

        val trn = saved.single().shouldBeInstanceOf<Expense>()
        trn.title?.value shouldBe "Paid back to Ravi: installment 2"
        trn.metadata.excludeFromReports shouldBe true
    }
    // endregion
}
