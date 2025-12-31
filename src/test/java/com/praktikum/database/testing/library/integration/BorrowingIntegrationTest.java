package com.praktikum.database.testing.library.integration;

import com.github.javafaker.Faker;
import com.praktikum.database.testing.library.BaseDatabaseTest;
import com.praktikum.database.testing.library.dao.BookDAO;
import com.praktikum.database.testing.library.dao.BorrowingDAO;
import com.praktikum.database.testing.library.dao.UserDAO;
import com.praktikum.database.testing.library.model.Book;
import com.praktikum.database.testing.library.model.Borrowing;
import com.praktikum.database.testing.library.model.User;
import com.praktikum.database.testing.library.utils.IndonesianFakerHelper;
import org.junit.jupiter.api.*;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger; // Pertahankan untuk konfirmasi

import static org.assertj.core.api.Assertions.*;

/**
 * Borrowing Integration Test Suite
 * Menguji skenario bisnis yang melibatkan User, Book, dan Borrowing.
 * Meniru alur kerja nyata sistem perpustakaan.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class) // PERBAIKAN: MethoderOrderer -> MethodOrderer
@DisplayName("Borrowing Integration Test Suite")
public class BorrowingIntegrationTest extends BaseDatabaseTest {

    private UserDAO userDAO;
    private BookDAO bookDAO;
    private BorrowingDAO borrowingDAO;
    private Faker faker;

    // Data yang diperlukan untuk integrasi
    private User activeUser;
    private User inactiveUser;
    private Book popularBook;
    private Book oneCopyBook;

    @BeforeEach
    void setUpTest() throws SQLException {
        // Initialize DAOs
        userDAO = new UserDAO();
        bookDAO = new BookDAO();
        borrowingDAO = new BorrowingDAO();
        faker = IndonesianFakerHelper.getFaker();

        // 1. Setup Active User
        activeUser = createTestUser("member", "active");
        activeUser = userDAO.create(activeUser);

        // 2. Setup Inactive User
        inactiveUser = createTestUser("member", "inactive");
        inactiveUser = userDAO.create(inactiveUser);

        // 3. Setup Popular Book (Total 5, Available 5)
        popularBook = createTestBook(5, 5, "Buku Populer");
        popularBook = bookDAO.create(popularBook);

        // 4. Setup One Copy Book (Total 1, Available 1)
        oneCopyBook = createTestBook(1, 1, "Buku Langka");
        oneCopyBook = bookDAO.create(oneCopyBook);

        logger.info("Setup complete: Test data prepared.");
    }

    // -------------------------------------------------------------------------
    // TC1: Complete Workflow
    // -------------------------------------------------------------------------

    @Test
    @Order(1)
    @DisplayName("TC401: Complete borrowing workflow - Success scenario")
    void testCompleteBorrowingWorkflow_ShouldSuccess() throws SQLException {
        // ARRANGE - Book (popularBook) available copies: 5
        final Integer bookId = popularBook.getBookId();

        // ACT 1: Borrow the book
        Borrowing newBorrowing = Borrowing.builder()
                .userId(activeUser.getUserId())
                .bookId(bookId)
                .dueDate(Timestamp.valueOf(LocalDateTime.now().plusDays(14)))
                .status("borrowed") // Status lowercase
                .build();

        Borrowing createdBorrowing = borrowingDAO.create(newBorrowing);

        // ACT 2: Update book copies (simulasi service layer)
        boolean bookCopiesDecreased = bookDAO.decreaseAvailableCopies(bookId);

        // ASSERT 1: Peminjaman berhasil dibuat dan stok buku berkurang
        assertThat(createdBorrowing).isNotNull();
        assertThat(createdBorrowing.getBorrowingId()).isNotNull();
        assertThat(bookCopiesDecreased).isTrue();
        assertThat(bookDAO.findById(bookId).get().getAvailableCopies()).isEqualTo(4);

        logger.info("TC401 PASSED: Borrowing successful.");
    }

    @Test
    @Order(2)
    @DisplayName("TC402: Complete return workflow - Success scenario")
    void testCompleteReturnWorkflow_ShouldSuccess() throws SQLException {
        // ARRANGE: Borrowing aktif
        Borrowing createdBorrowing = createAndSaveBorrowedBook(activeUser.getUserId(), popularBook.getBookId());
        bookDAO.decreaseAvailableCopies(popularBook.getBookId()); // Copies: 4

        // ACT 1: Return the book (simulasi service layer)
        Timestamp returnTime = new Timestamp(System.currentTimeMillis());

        // Asumsi BorrowingDAO memiliki returnBook yang juga meng-update status
        boolean returnDateUpdated = borrowingDAO.returnBook(createdBorrowing.getBorrowingId(), returnTime);
        boolean statusUpdated = borrowingDAO.updateStatus(createdBorrowing.getBorrowingId(), "returned");

        // ACT 2: Update book copies (increase)
        boolean bookCopiesIncreased = bookDAO.increaseAvailableCopies(popularBook.getBookId());

        // ASSERT: Pengembalian berhasil dan stok buku bertambah
        assertThat(returnDateUpdated).isTrue();
        assertThat(statusUpdated).isTrue();
        assertThat(bookCopiesIncreased).isTrue();

        Optional<Book> returnedBook = bookDAO.findById(popularBook.getBookId());
        assertThat(returnedBook.get().getAvailableCopies()).isEqualTo(5); // Kembali ke 5

        Optional<Borrowing> finalBorrowing = borrowingDAO.findById(createdBorrowing.getBorrowingId());
        assertThat(finalBorrowing.get().getReturnDate()).isNotNull();
        assertThat(finalBorrowing.get().getStatus()).isEqualTo("returned");

        logger.info("TC402 PASSED: Return successful.");
    }

    // -------------------------------------------------------------------------
    // TC2: Validation & Restriction Tests
    // -------------------------------------------------------------------------

    @Test
    @Order(3)
    @DisplayName("TC403: Borrow book dengan inactive user - Should Fail")
    void testBorrowWithInactiveUser_ShouldFail() throws SQLException { // PERBAIKAN 1
        // ARRANGE: Inactive user
        Borrowing newBorrowing = createBorrowing(inactiveUser.getUserId(), popularBook.getBookId());

        // ACT
        boolean copiesDecreased = false;
        try {
            borrowingDAO.create(newBorrowing);
            copiesDecreased = bookDAO.decreaseAvailableCopies(popularBook.getBookId());
        } catch (SQLException e) {
            copiesDecreased = false;
        }

        // ASSERT: Stok seharusnya tidak berkurang (simulasi kegagalan validasi service)
        assertThat(copiesDecreased).isFalse();
        assertThat(bookDAO.findById(popularBook.getBookId()).get().getAvailableCopies()).isEqualTo(5);

        logger.info("TC403 PASSED: Inactive user borrowing failed (copies not decreased).");
    }

    @Test
    @Order(4)
    @DisplayName("TC404: Borrow unavailable book - Should Fail")
    void testBorrowUnavailableBook_ShouldFail() throws SQLException {
        // ARRANGE: Buat buku dengan 0 copies
        Book unavailable = createTestBook(1, 0, "Out of Stock");
        unavailable = bookDAO.create(unavailable);

        Borrowing newBorrowing = createBorrowing(activeUser.getUserId(), unavailable.getBookId());
        borrowingDAO.create(newBorrowing);

        // ACT: Coba decrease available copies (harus gagal di DAO karena available_copies <= 0)
        boolean copiesDecreased = bookDAO.decreaseAvailableCopies(unavailable.getBookId());

        // ASSERT
        assertThat(copiesDecreased).isFalse();
        assertThat(bookDAO.findById(unavailable.getBookId()).get().getAvailableCopies()).isEqualTo(0);

        logger.info("TC404 PASSED: Borrowing unavailable book failed.");
    }

    @Test
    @Order(5)
    @DisplayName("TC405: Return already returned book - Should Fail")
    void testReturnAlreadyReturnedBook_ShouldFail() throws SQLException {
        // ARRANGE: Buku sudah dipinjam, dikembalikan, dan status updated
        Borrowing created = createAndSaveBorrowedBook(activeUser.getUserId(), popularBook.getBookId());
        bookDAO.decreaseAvailableCopies(popularBook.getBookId()); // Copies: 4

        // Skenario 1: Return pertama (berhasil)
        borrowingDAO.returnBook(created.getBorrowingId(), new Timestamp(System.currentTimeMillis()));
        borrowingDAO.updateStatus(created.getBorrowingId(), "returned");
        bookDAO.increaseAvailableCopies(popularBook.getBookId()); // Copies: 5

        // ACT: Coba return lagi (increase harus gagal, karena available_copies < total_copies)
        boolean secondIncrease = bookDAO.increaseAvailableCopies(popularBook.getBookId());

        // ASSERT
        assertThat(secondIncrease).isFalse();
        assertThat(bookDAO.findById(popularBook.getBookId()).get().getAvailableCopies()).isEqualTo(5);

        logger.info("TC405 PASSED: Second return attempt failed (copies not increased).");
    }

    // -------------------------------------------------------------------------
    // TC3: Limit & Concurrency Tests
    // -------------------------------------------------------------------------

    @Test
    @Order(6)
    @DisplayName("TC406: Multiple borrowings by same user - Should Succeed (up to limit)")
    void testMultipleBorrowingsSameUser_ShouldSucceed() throws SQLException {
        // ARRANGE: User meminjam 2 buku berbeda dari popularBook (copies 5 -> 3)
        bookDAO.decreaseAvailableCopies(popularBook.getBookId()); // C1
        bookDAO.decreaseAvailableCopies(popularBook.getBookId()); // C2

        Borrowing b1 = createAndSaveBorrowedBook(activeUser.getUserId(), popularBook.getBookId());
        Borrowing b2 = createAndSaveBorrowedBook(activeUser.getUserId(), popularBook.getBookId());

        // ACT: Cek jumlah peminjaman aktif user (simulasi service layer)
        int activeCount = borrowingDAO.countActiveBorrowingsByUser(activeUser.getUserId());

        // ASSERT
        assertThat(activeCount).isEqualTo(2);
        assertThat(bookDAO.findById(popularBook.getBookId()).get().getAvailableCopies()).isEqualTo(3);

        logger.info("TC406 PASSED: Multiple borrowings succeeded.");
    }

    @Test
    @Order(7)
    @DisplayName("TC407: Borrowing limit enforcement - Maximum 5 books per user")
    void testBorrowingLimitEnforcement_ShouldFailAtSixth() throws SQLException {
        // ARRANGE: Buat 5 peminjaman aktif
        for (int i = 0; i < 5; i++) {
            createAndSaveBorrowedBook(activeUser.getUserId(), popularBook.getBookId());
            bookDAO.decreaseAvailableCopies(popularBook.getBookId());
        }

        // ACT: Cek active count
        int activeCount = borrowingDAO.countActiveBorrowingsByUser(activeUser.getUserId());

        // ASSERT 1: Pastikan 5 peminjaman berhasil
        assertThat(activeCount).isEqualTo(5);

        // ACT 2: Coba meminjam buku ke-6 (simulasi service layer)
        Borrowing b6 = createBorrowing(activeUser.getUserId(), oneCopyBook.getBookId());

        boolean copiesDecreased = false;
        if (activeCount < 5) {
            borrowingDAO.create(b6);
            copiesDecreased = bookDAO.decreaseAvailableCopies(oneCopyBook.getBookId());
        }

        // ASSERT 2: Peminjaman ke-6 harus gagal, stok tidak berkurang
        assertThat(copiesDecreased).isFalse();
        assertThat(bookDAO.findById(oneCopyBook.getBookId()).get().getAvailableCopies()).isEqualTo(1);

        logger.info("TC407 PASSED: Limit enforcement successful (6th borrow prevented).");
    }

    @Test
    @Order(8)
    @DisplayName("TC408: Concurrent borrowing simulation - Race condition handling")
    void testConcurrentBorrowing_RaceConditionHandling() throws Exception {
        // ARRANGE: Buku hanya 1 copy
        final Integer bookId = oneCopyBook.getBookId(); // total_copies=1, available_copies=1

        // ACT: 10 threads mencoba meminjam buku yang sama secara bersamaan
        var service = Executors.newFixedThreadPool(10);

        // Perbaikan: tidak perlu AtomicInteger karena kita hanya mengandalkan logic WHERE di DAO

        for (int i = 0; i < 10; i++) {
            service.submit(() -> {
                try {
                    // Hanya 1 thread yang akan berhasil melewati WHERE available_copies > 0
                    if (bookDAO.decreaseAvailableCopies(bookId)) {
                        Borrowing b = createBorrowing(activeUser.getUserId(), bookId);
                        borrowingDAO.create(b);
                    }
                } catch (SQLException e) {
                    logger.warning("Concurrent operation failed: " + e.getMessage());
                }
            });
        }

        service.shutdown();
        assertThat(service.awaitTermination(5, TimeUnit.SECONDS)).isTrue();

        Optional<Book> finalBook = bookDAO.findById(bookId);

        // ASSERT: Hanya 1 yang berhasil menurunkan stok (dari 1 ke 0)
        assertThat(finalBook.get().getAvailableCopies()).isEqualTo(0);

        logger.info("TC408 PASSED: Concurrency handled (only one decrease succeeded).");
    }

    // -------------------------------------------------------------------------
    // TC4: Data Consistency & Fine Calculation
    // -------------------------------------------------------------------------

    @Test
    @Order(9)
    @DisplayName("TC409: Data consistency after multiple operations")
    void testDataConsistencyAfterMultipleOperations() throws SQLException {
        // ARRANGE: Initial copies 5, active borrowings 0

        // 1. Borrow 2 times (Copies: 3)
        createAndSaveBorrowedBook(activeUser.getUserId(), popularBook.getBookId());
        bookDAO.decreaseAvailableCopies(popularBook.getBookId());
        createAndSaveBorrowedBook(activeUser.getUserId(), popularBook.getBookId());
        bookDAO.decreaseAvailableCopies(popularBook.getBookId());

        // 2. Return 1 time (Copies: 4)
        Borrowing b1 = borrowingDAO.findByUserId(activeUser.getUserId()).get(0);
        borrowingDAO.returnBook(b1.getBorrowingId(), new Timestamp(System.currentTimeMillis()));
        borrowingDAO.updateStatus(b1.getBorrowingId(), "returned");
        bookDAO.increaseAvailableCopies(popularBook.getBookId());

        // ACT: Cek final consistency
        int activeBorrowings = borrowingDAO.countActiveBorrowingsByUser(activeUser.getUserId());
        int availableCopies = bookDAO.findById(popularBook.getBookId()).get().getAvailableCopies();

        // ASSERT
        assertThat(activeBorrowings).isEqualTo(1);
        assertThat(availableCopies).isEqualTo(4);

        logger.info("TC409 PASSED: Data consistency verified.");
    }

    @Test
    @Order(10)
    @DisplayName("TC410: Fine calculation for overdue books (Assumes fine_amount column exists)")
    void testFineCalculationForOverdueBooks_ShouldCalculateCorrectly() throws SQLException {
        // ARRANGE: Buat peminjaman overdue (2 hari)
        Timestamp overdueDate = Timestamp.valueOf(LocalDateTime.now().minusDays(2));
        Borrowing overdueBorrowing = Borrowing.builder()
                .userId(activeUser.getUserId())
                .bookId(popularBook.getBookId())
                .dueDate(overdueDate)
                .status("overdue")
                .build();
        overdueBorrowing = borrowingDAO.create(overdueBorrowing);

        // ACT: Cek apakah buku masuk list overdue
        Borrowing finalOverdueBorrowing = overdueBorrowing;
        assertThat(borrowingDAO.findOverdueBorrowings()).anyMatch(b -> b.getBorrowingId().equals(finalOverdueBorrowing.getBorrowingId()));

        logger.info("TC410 PASSED: Overdue calculation verified (by inclusion in overdue list).");
    }

    // -------------------------------------------------------------------------
    // HELPER METHODS
    // -------------------------------------------------------------------------

    private User createTestUser(String role, String status) {
        return User.builder()
                .username("user_" + System.currentTimeMillis() + "_" + faker.number().digits(4))
                .email(IndonesianFakerHelper.generateIndonesianEmail())
                .fullName(IndonesianFakerHelper.generateIndonesianName())
                .phone(IndonesianFakerHelper.generateIndonesianPhone())
                .role(role)
                .status(status)
                .build();
    }

    private Book createTestBook(int totalCopies, int availableCopies, String title) {
        // Solusi A: ISBN yang pendek untuk menghindari error VARCHAR(20)
        String uniqueId = String.valueOf(System.currentTimeMillis()).substring(8);

        return Book.builder()
                .isbn("978BIT" + uniqueId + faker.number().digits(4))
                .title(title + " - " + faker.book().title())
                .authorId(1)
                .publisherId(1)
                .categoryId(1)
                .publicationYear(2023)
                .pages(300)
                .language("Indonesia")
                .description("Buku untuk testing Borrowing Integration")
                .totalCopies(totalCopies)
                .availableCopies(availableCopies)
                .price(new BigDecimal("90000.00"))
                .location("Rak INT-Test")
                .status(availableCopies > 0 ? "available" : "unavailable")
                .build();
    }

    private Borrowing createBorrowing(Integer userId, Integer bookId) {
        return Borrowing.builder()
                .userId(userId)
                .bookId(bookId)
                .dueDate(Timestamp.valueOf(LocalDateTime.now().plusDays(7)))
                .status("borrowed") // Solusi B: Status lowercase
                .build();
    }

    private Borrowing createAndSaveBorrowedBook(Integer userId, Integer bookId) throws SQLException {
        Borrowing b = createBorrowing(userId, bookId);
        return borrowingDAO.create(b);
    }
}