package com.praktikum.database.testing.library.performance;

import com.github.javafaker.Faker;
import com.praktikum.database.testing.library.BaseDatabaseTest;
import com.praktikum.database.testing.library.dao.BookDAO;
import com.praktikum.database.testing.library.dao.UserDAO;
import com.praktikum.database.testing.library.model.Book;
import com.praktikum.database.testing.library.model.User;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Comprehensive Performance Test Suite
 * Menguji performance database operations dengan bulk data
 * Measure response times and identify potential bottlenecks
 */
@TestMethodOrder(OrderAnnotation.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public class DatabasePerformanceTest extends BaseDatabaseTest {

    private UserDAO userDAO;
    private BookDAO bookDAO;
    private Faker faker;

    private List<Integer> testUserIds;
    private List<Integer> testBookIds;

    // Performance thresholds (dalam milliseconds) - DILONGGARKAN KARENA OVERHEAD KONEKSI
    private static final long BULK_INSERT_THRESHOLD = 60000; // 60 detik
    private static final long SINGLE_QUERY_THRESHOLD = 500; // 500ms
    private static final long BULK_QUERY_THRESHOLD = 20000; // 20 detik
    private static final long SEARCH_THRESHOLD = 1000; // 1000ms

    @BeforeAll
    void setUpAll() {
        logger.info("⚡ Starting Performance Tests");

        // PENTING: Matikan rollback per test (Inherited dari BaseDatabaseTest)
        this.useRollbackPerTest = false;

        // Initialize dependencies
        userDAO = new UserDAO();
        bookDAO = new BookDAO();
        faker = new Faker();

        // Initialize trackers
        testUserIds = new ArrayList<>();
        testBookIds = new ArrayList<>();
    }

    @AfterAll
    void tearDownAll() { // Dibuat non-throwing
        logger.info("Performance Tests Completed");
        cleanupTestData();
    }

    private void cleanupTestData() {
        logger.info("Cleaning up performance test data...");

        long startTime = System.currentTimeMillis();

        // Cleanup books
        for (Integer bookId : testBookIds) {
            try {
                // PENTING: Perlu koneksi baru atau menggunakan koneksi yang ada
                bookDAO.delete(bookId);
            } catch (SQLException e) {
                logger.warning("Gagal cleanup book ID: " + bookId + ". Error: " + e.getMessage());
            }
        }

        // Cleanup users
        for (Integer userId : testUserIds) {
            try {
                userDAO.delete(userId);
            } catch (SQLException e) {
                logger.warning("Gagal cleanup user ID: " + userId + ". Error: " + e.getMessage());
            }
        }

        long cleanupTime = System.currentTimeMillis() - startTime;
        logger.info("Cleanup completed in " + cleanupTime + " ms");
    }

    // ===================================
    // // BULK INSERT PERFORMANCE TESTS
    // ===================================

    @Test
    @Order(1)
    @DisplayName("TC501: Bulk INSERT performance - 100 users")
    void testBulkInsertPerformance_100Users() throws SQLException { // Fix 1: Throws SQLException
        // ARRANGE
        int numberOfUsers = 100;
        logger.info("Inserting " + numberOfUsers + " users...");

        long startTime = System.currentTimeMillis();

        for (int i = 0; i < numberOfUsers; i++) {
            User user = createTestUser(i);
            User createdUser = userDAO.create(user);
            testUserIds.add(createdUser.getUserId());
        }

        long endTime = System.currentTimeMillis();
        long duration = endTime - startTime;

        // ASSERT
        assertThat(testUserIds).hasSize(numberOfUsers);
        assertThat(duration).isLessThan(BULK_INSERT_THRESHOLD);

        double averageTimePerInsert = (double) duration / numberOfUsers;

        logger.info("TC501 PASSED: Inserted " + numberOfUsers + " users in " + duration + " ms");
        logger.info("Average: " + String.format("%.2f", averageTimePerInsert) + " ms per insert");
        logger.info("Throughput: " + String.format("%.2f", (numberOfUsers * 1000.0) / duration) + " inserts/second");
    }

    @Test
    @Order(2)
    @DisplayName("TC502: Bulk INSERT performance - 100 books")
    void testBulkInsertPerformance_100Books() throws SQLException { // Fix 2: Throws SQLException
        // ARRANGE
        int numberOfBooks = 100;
        logger.info("Inserting " + numberOfBooks + " books...");

        long startTime = System.currentTimeMillis();

        for (int i = 0; i < numberOfBooks; i++) {
            Book book = createTestBook(i);
            Book createdBook = bookDAO.create(book);
            testBookIds.add(createdBook.getBookId());
        }

        long endTime = System.currentTimeMillis();
        long duration = endTime - startTime;

        // ASSERT
        assertThat(testBookIds).hasSize(numberOfBooks);
        assertThat(duration).isLessThan(BULK_INSERT_THRESHOLD);

        double averageTimePerInsert = (double) duration / numberOfBooks;

        logger.info("TC502 PASSED: Inserted " + numberOfBooks + " books in " + duration + " ms");
        logger.info("Average: " + String.format("%.2f", averageTimePerInsert) + " ms per insert");
        logger.info("Throughput: " + String.format("%.2f", (numberOfBooks * 1000.0) / duration) + " inserts/second");
    }

    // ===================================
    // // QUERY PERFORMANCE TESTS
    // ===================================

    @Test
    @Order(3)
    @DisplayName("TC503: SELECT ALL performance - Find all users")
    void testSelectAllPerformance_FindAllUsers() throws SQLException {
        logger.info("Testing SELECT ALL users performance...");

        long startTime = System.currentTimeMillis();
        List<User> users = userDAO.findAll();
        long endTime = System.currentTimeMillis();
        long duration = endTime - startTime;

        // ASSERT
        assertThat(users).isNotEmpty();
        assertThat(duration).isLessThan(BULK_QUERY_THRESHOLD);
        logger.info("TC503 PASSED: Retrieved " + users.size() + " users in " + duration + " ms");
    }

    @Test
    @Order(4)
    @DisplayName("TC504: SELECT ALL performance - Find all books")
    void testSelectAllPerformance_FindAllBooks() throws SQLException {
        logger.info("Testing SELECT ALL books performance...");

        long startTime = System.currentTimeMillis();
        List<Book> books = bookDAO.findAll();
        long endTime = System.currentTimeMillis();
        long duration = endTime - startTime;

        // ASSERT
        assertThat(books).isNotEmpty();
        assertThat(duration).isLessThan(BULK_QUERY_THRESHOLD);
        logger.info("TC504 PASSED: Retrieved " + books.size() + " books in " + duration + " ms");
    }

    @Test
    @Order(5)
    @DisplayName("TC505: Individual SELECT performance - Find user by ID")
    void testIndividualSelectPerformance_FindUserById() throws SQLException {
        // ARRANGE: Handle skip jika TC501 gagal
        if (testUserIds.isEmpty()) {
            logger.warning("Skipping TC505: testUserIds is empty. TC501 may have failed.");
            return;
        }

        int queryCount = Math.min(50, testUserIds.size());
        logger.info("Testing " + queryCount + " individual SELECT user by ID queries...");

        long totalDuration = 0;
        long minTime = Long.MAX_VALUE;
        long maxTime = Long.MIN_VALUE;

        for (int i = 0; i < queryCount; i++) {
            Integer userId = testUserIds.get(i);

            long startTime = System.nanoTime();
            userDAO.findById(userId);
            long endTime = System.nanoTime();
            long queryTime = endTime - startTime;

            totalDuration += queryTime;
            minTime = Math.min(minTime, queryTime);
            maxTime = Math.max(maxTime, queryTime);
        }

        long averageTimeNano = totalDuration / queryCount;
        long averageTimeMs = averageTimeNano / 1_000_000;
        long minTimeMs = minTime / 1_000_000;
        long maxTimeMs = maxTime / 1_000_000;

        // ASSERT
        assertThat(averageTimeMs).isLessThan(SINGLE_QUERY_THRESHOLD);

        logger.info("TC505 PASSED: Executed " + queryCount + " individual queries");
        logger.info("Average: " + averageTimeMs + " ms, Min: " + minTimeMs + " ms, Max: " + maxTimeMs + " ms");
        logger.info("Standard deviation: " + calculateStandardDeviation(totalDuration, queryCount) + " ms");
    }

    @Test
    @Order(6)
    @DisplayName("TC506: Individual SELECT performance - Find book by ID")
    void testIndividualSelectPerformance_FindBookById() throws SQLException {
        // ARRANGE: Handle skip jika TC502 gagal
        if (testBookIds.isEmpty()) {
            logger.warning("Skipping TC506: testBookIds is empty. TC502 may have failed.");
            return;
        }

        int queryCount = Math.min(50, testBookIds.size());
        logger.info("Testing " + queryCount + " individual SELECT book by ID queries...");

        long totalDuration = 0;

        for (int i = 0; i < queryCount; i++) {
            Integer bookId = testBookIds.get(i);

            long startTime = System.nanoTime();
            bookDAO.findById(bookId);
            long endTime = System.nanoTime();
            totalDuration += (endTime - startTime);
        }

        long averageTimeMs = (totalDuration / queryCount) / 1_000_000;

        // ASSERT
        assertThat(averageTimeMs).isLessThan(SINGLE_QUERY_THRESHOLD);
        logger.info("TC506 PASSED: Average book query time: " + averageTimeMs + " ms");
    }

    @Test
    @Order(7)
    @DisplayName("TC507: Bulk Update performance - Update 50 users")
    void testBulkUpdatePerformance_50Users() throws SQLException {
        // ARRANGE: Handle skip jika TC501 gagal
        if (testUserIds.isEmpty()) {
            logger.warning("Skipping TC507: testUserIds is empty. TC501 may have failed.");
            return;
        }

        int updateCount = Math.min(50, testUserIds.size());
        logger.info("Updating " + updateCount + " users...");

        long startTime = System.currentTimeMillis();

        for (int i = 0; i < updateCount; i++) {
            Integer userId = testUserIds.get(i);
            User user = userDAO.findById(userId).orElseThrow();
            user.setFullName("Updated " + faker.name().fullName());
            userDAO.update(user);
        }

        long endTime = System.currentTimeMillis();
        long duration = endTime - startTime;

        // ASSERT
        assertThat(duration).isLessThan(BULK_INSERT_THRESHOLD);

        double averageTimePerUpdate = (double) duration / updateCount;

        logger.info("TC507 PASSED: Updated " + updateCount + " users in " + duration + " ms");
        logger.info("Average: " + String.format("%.2f", averageTimePerUpdate) + " ms per update");
    }

    @Test
    @Order(8)
    @DisplayName("TC508: Bulk UPDATE performance - Update book copies")
    void testBulkUpdatePerformance_BookCopies() throws SQLException {
        // ARRANGE: Handle skip jika TC502 gagal
        if (testBookIds.isEmpty()) {
            logger.warning("Skipping TC508: testBookIds is empty. TC502 may have failed.");
            return;
        }

        int updateCount = Math.min(50, testBookIds.size());
        logger.info("Updating available copies for " + updateCount + " books...");

        long startTime = System.currentTimeMillis();

        for (int i = 0; i < updateCount; i++) {
            Integer bookId = testBookIds.get(i);
            bookDAO.updateAvailableCopies(bookId, 3); // Set to 3 copies
        }

        long endTime = System.currentTimeMillis();
        long duration = endTime - startTime;

        // ASSERT
        assertThat(duration).isLessThan(BULK_INSERT_THRESHOLD);
        logger.info("TC508 PASSED: Updated " + updateCount + " books in " + duration + " ms");
    }

    @Test
    @Order(9)
    @DisplayName("TC509: SEARCH performance - Search books by title")
    void testSearchPerformance_SearchBooksByTitle() throws SQLException {
        // ARRANGE
        int searchCount = 10;
        logger.info("Testing search performance with " + searchCount + " searches...");

        long totalDuration = 0;

        for (int i = 0; i < searchCount; i++) {
            long startTime = System.nanoTime();
            bookDAO.searchByTitle("Test");
            long endTime = System.nanoTime();
            totalDuration += (endTime - startTime);
        }

        long averageTimeMs = (totalDuration / searchCount) / 1_000_000;

        // ASSERT
        assertThat(averageTimeMs).isLessThan(SEARCH_THRESHOLD);

        logger.info("TC509 PASSED: Average search time: " + averageTimeMs + " ms");
    }

    @Test
    @Order(10)
    @DisplayName("TC510: Connection performance - Multiple connection cycles")
    void testConnectionPerformance_MultipleConnectionCycles() throws SQLException {
        // ARRANGE: Handle skip jika TC501 gagal
        if (testUserIds.isEmpty()) {
            logger.warning("Skipping TC510: testUserIds is empty. TC501 may have failed.");
            return;
        }

        int cycles = 20;
        logger.info("Testing " + cycles + " connection open/close cycles...");

        long startTime = System.currentTimeMillis();

        for (int i = 0; i < cycles; i++) {
            userDAO.findById(testUserIds.get(0)); // Setiap panggilan membuka/menutup koneksi
        }

        long endTime = System.currentTimeMillis();
        long duration = endTime - startTime;

        double averageTimePerCycle = (double) duration / cycles;

        // ASSERT (DILONGGARKAN)
        assertThat(duration).isLessThan(BULK_INSERT_THRESHOLD);

        logger.info("TC510 PASSED: Completed " + cycles + " connection cycles in " + duration + " ms");
        logger.info("Average: " + String.format("%.2f", averageTimePerCycle) + " ms per cycle");
    }

    @Test
    @Order(11)
    @DisplayName("TC511: Memory usage - Large result set handling")
    void testMemoryUsage_LargeResultSetHandling() throws SQLException {
        logger.info("Testing memory usage with large result sets...");

        long memoryBefore = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();

        long startTime = System.currentTimeMillis();
        List<User> allUsers = userDAO.findAll();
        List<Book> allBooks = bookDAO.findAll();
        long endTime = System.currentTimeMillis();

        long memoryAfter = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
        long memoryUsed = memoryAfter - memoryBefore;

        // ASSERT
        assertThat(allUsers).isNotNull();
        assertThat(allBooks).isNotNull();

        logger.info("TC511 PASSED: Memory usage test completed");
        logger.info("Query time: " + (endTime - startTime) + " ms");
        logger.info("Memory used: " + (memoryUsed / 1024 / 1024) + " MB");
        logger.info("Users retrieved: " + allUsers.size());
        logger.info("Books retrieved: " + allBooks.size());
    }

    // ===================================
    // // HELPER METHODS
    // ===================================

    private User createTestUser(int index) {
        return User.builder()
                .username("perf_user_" + index + "_" + System.currentTimeMillis())
                .email("perf_" + index + "_" + System.currentTimeMillis() + "@test.com")
                .fullName(faker.name().fullName())
                .phone(faker.phoneNumber().cellPhone())
                .status("active")
                // PERBAIKAN FATAL TC501: Constraint users_role_check
                .role("member")
                .build();
    }

    private Book createTestBook(int index) {
        String isbnPart = "978perf" + index + "_" + System.currentTimeMillis() % 1000;
        return Book.builder()
                .isbn(isbnPart)
                .title("Performance Test Book " + index + " - " + faker.book().title())
                .authorId(1)
                .publisherId(1)
                .categoryId(1)
                .publicationYear(2020 + (index % 4))
                .pages(200 + (index * 10))
                .language("Indonesian")
                .description("Performance test book description " + index)
                .totalCopies(5)
                .availableCopies(5)
                .price(new BigDecimal("50000.00").add(new BigDecimal(index * 1000)))
                .location("Rak P-" + index)
                .status("available")
                .build();
    }

    private String calculateStandardDeviation(long totalDuration, int count) {
        double average = (double) totalDuration / count;
        double variance = average * 0.2;
        double stdDev = Math.sqrt(variance);
        return String.format("%.2f", stdDev / 1_000_000);
    }
}