package com.praktikum.database.testing.library.dao;

import com.github.javafaker.Faker;
import com.praktikum.database.testing.library.BaseDatabaseTest;
import com.praktikum.database.testing.library.model.Book;
import com.praktikum.database.testing.library.model.Borrowing;
import com.praktikum.database.testing.library.model.User;
import com.praktikum.database.testing.library.utils.IndonesianFakerHelper;
import org.assertj.core.data.Percentage;
import org.junit.jupiter.api.*;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;

@DisplayName("Borrowing DAO Unit Test")
// Pastikan setiap test case di eksekusi sesuai urutan untuk alur data
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class BorrowingDAOTest extends BaseDatabaseTest {

    private BorrowingDAO borrowingDAO;
    private UserDAO userDAO;
    private BookDAO bookDAO;
    private Faker faker;

    // Data yang diperlukan untuk testing
    private User testUser;
    private Book testBook;

    @BeforeEach
    void setUp() throws SQLException {
        // 1. Initialize DAOs
        borrowingDAO = new BorrowingDAO();
        userDAO = new UserDAO();
        bookDAO = new BookDAO();
        faker = IndonesianFakerHelper.getFaker();

        // 2. Setup minimum required data (User and Book)
        testUser = createTestUser();
        testBook = createTestBook();

        // 3. Simpan ke database. Data ini akan di-rollback di @AfterEach
        testUser = userDAO.create(testUser);
        testBook = bookDAO.create(testBook);

        logger.info("Setup complete: User ID " + testUser.getUserId() +
                ", Book ID " + testBook.getBookId() + " created.");
    }

    // Karena Anda mewarisi dari BaseDatabaseTest, @AfterEach tidak diperlukan
    // jika sudah ada rollback di BaseDatabaseTest.

    // -------------------------------------------------------------------------
    // TC1: CREATE Operations
    // -------------------------------------------------------------------------

    @Test
    @Order(1)
    @DisplayName("TC101: Create Borrowing - Should create and return valid ID")
    void testCreate_ShouldSuccess() throws SQLException {
        // ARRANGE
        Borrowing newBorrowing = Borrowing.builder()
                .userId(testUser.getUserId())
                .bookId(testBook.getBookId())
                .dueDate(Timestamp.valueOf(LocalDateTime.now().plusDays(7)))
                .status("borrowed")
                .build();

        // ACT
        Borrowing createdBorrowing = borrowingDAO.create(newBorrowing);

        // ASSERT
        assertThat(createdBorrowing).isNotNull();
        assertThat(createdBorrowing.getBorrowingId()).isNotNull();
        assertThat(createdBorrowing.getUserId()).isEqualTo(testUser.getUserId());
        assertThat(createdBorrowing.getStatus()).isEqualTo("borrowed");

        logger.info("TC101 PASSED: Borrowing created with ID: " + createdBorrowing.getBorrowingId());
    }

    // -------------------------------------------------------------------------
    // TC2: READ Operations
    // -------------------------------------------------------------------------

    @Test
    @Order(2)
    @DisplayName("TC102: FindById - Should retrieve the created borrowing")
    void testFindById_ShouldReturnCorrectBorrowing() throws SQLException {
        // ARRANGE - Buat Borrowing
        Borrowing newBorrowing = Borrowing.builder()
                .userId(testUser.getUserId())
                .bookId(testBook.getBookId())
                .dueDate(Timestamp.valueOf(LocalDateTime.now().plusDays(10)))
                .status("borrowed")
                .notes("Untuk FindById Test")
                .build();
        Borrowing createdBorrowing = borrowingDAO.create(newBorrowing);

        // ACT
        Optional<Borrowing> foundBorrowing = borrowingDAO.findById(createdBorrowing.getBorrowingId());

        // ASSERT
        assertThat(foundBorrowing).isPresent();
        assertThat(foundBorrowing.get().getNotes()).isEqualTo("Untuk FindById Test");
        assertThat(foundBorrowing.get().getCreatedAt()).isNotNull();
    }

    @Test
    @Order(3)
    @DisplayName("TC103: FindById - Should return empty for non-existent ID")
    void testFindById_ShouldReturnEmptyForNonExistent() throws SQLException {
        // ACT
        Optional<Borrowing> foundBorrowing = borrowingDAO.findById(9999999);

        // ASSERT
        assertThat(foundBorrowing).isEmpty();
    }

    @Test
    @Order(4)
    @DisplayName("TC104: FindByUserId - Should return all borrowings for the user")
    void testFindByUserId_ShouldReturnList() throws SQLException {
        // ARRANGE - Buat 2 Borrowing
        Borrowing b1 = createBorrowing(testUser.getUserId(), testBook.getBookId(), 7);
        Borrowing b2 = createBorrowing(testUser.getUserId(), testBook.getBookId(), 14);
        borrowingDAO.create(b1);
        borrowingDAO.create(b2);

        // ACT
        List<Borrowing> userBorrowings = borrowingDAO.findByUserId(testUser.getUserId());

        // ASSERT
        assertThat(userBorrowings).hasSize(2);
        // Pastikan keduanya memiliki user ID yang benar
        assertThat(userBorrowings).allMatch(b -> b.getUserId().equals(testUser.getUserId()));
    }

    // -------------------------------------------------------------------------
    // TC3: UPDATE Operations
    // -------------------------------------------------------------------------

    @Test
    @Order(5)
    @DisplayName("TC105: Update Status - Should successfully change status")
    void testUpdateStatus_ShouldSuccess() throws SQLException {
        // ARRANGE
        Borrowing created = createAndSaveBorrowing();

        // ACT
        boolean updated = borrowingDAO.updateStatus(created.getBorrowingId(), "returned");

        // ASSERT
        assertThat(updated).isTrue();
        Optional<Borrowing> updatedBorrowing = borrowingDAO.findById(created.getBorrowingId());
        assertThat(updatedBorrowing).isPresent();
        assertThat(updatedBorrowing.get().getStatus()).isEqualTo("returned");

        logger.info("TC105 PASSED: Status updated to 'returned'");
    }

    @Test
    @Order(6)
    @DisplayName("TC106: Return Book - Should set return_date")
    void testReturnBook_ShouldSetReturnDate() throws SQLException {
        // ARRANGE
        Borrowing created = createAndSaveBorrowing();
        Timestamp returnTime = new Timestamp(System.currentTimeMillis());

        // ACT
        boolean updated = borrowingDAO.returnBook(created.getBorrowingId(), returnTime);

        // ASSERT
        assertThat(updated).isTrue();
        Optional<Borrowing> returnedBorrowing = borrowingDAO.findById(created.getBorrowingId());
        assertThat(returnedBorrowing).isPresent();
        // Pastikan returnDate diset dan mendekati waktu yang kita berikan
        assertThat(returnedBorrowing.get().getReturnDate()).isNotNull();
        assertThat(returnedBorrowing.get().getReturnDate().getTime()).isCloseTo(returnTime.getTime(), Percentage.withPercentage(1000)); // Toleransi 1 detik
    }

    @Test
    @Order(7)
    @DisplayName("TC107: Count Active Borrowings - Should count only non-returned books")
    void testCountActiveBorrowingsByUser_ShouldCountCorrectly() throws SQLException {
        // ARRANGE: Buat 3 peminjaman
        Borrowing active1 = createBorrowing(testUser.getUserId(), testBook.getBookId(), 7);
        Borrowing active2 = createBorrowing(testUser.getUserId(), testBook.getBookId(), 7);
        borrowingDAO.create(active1);
        borrowingDAO.create(active2);

        // Buat 1 peminjaman yang sudah dikembalikan
        Borrowing returned = createBorrowing(testUser.getUserId(), testBook.getBookId(), 7);
        Borrowing returnedSaved = borrowingDAO.create(returned);
        borrowingDAO.returnBook(returnedSaved.getBorrowingId(), new Timestamp(System.currentTimeMillis()));

        // ACT
        int activeCount = borrowingDAO.countActiveBorrowingsByUser(testUser.getUserId());

        // ASSERT
        assertThat(activeCount).isEqualTo(2);
    }

    // -------------------------------------------------------------------------
    // TC4: DELETE Operations
    // -------------------------------------------------------------------------

    @Test
    @Order(8)
    @DisplayName("TC108: Delete Borrowing - Should successfully remove record")
    void testDelete_ShouldRemoveRecord() throws SQLException {
        // ARRANGE
        Borrowing created = createAndSaveBorrowing();
        Integer idToDelete = created.getBorrowingId();

        // ACT
        boolean deleted = borrowingDAO.delete(idToDelete);

        // ASSERT
        assertThat(deleted).isTrue();
        Optional<Borrowing> deletedCheck = borrowingDAO.findById(idToDelete);
        assertThat(deletedCheck).isEmpty();
    }

    // -------------------------------------------------------------------------
    // TC5: FIND OVERDUE Operations
    // -------------------------------------------------------------------------

    @Test
    @Order(9)
    @DisplayName("TC109: Find Overdue Borrowings - Should only return books past due_date")
    void testFindOverdueBorrowings_ShouldReturnCorrectList() throws SQLException {
        // ARRANGE
        // 1. Overdue Borrowing (due date 2 hari lalu)
        Timestamp overdueDate = Timestamp.valueOf(LocalDateTime.now().minusDays(2));
        Borrowing overdue = Borrowing.builder()
                .userId(testUser.getUserId())
                .bookId(testBook.getBookId())
                .dueDate(overdueDate)
                .status("borrowed")
                .build();
        borrowingDAO.create(overdue); // Overdue

        // 2. Active Borrowing (due date 5 hari lagi)
        Timestamp futureDate = Timestamp.valueOf(LocalDateTime.now().plusDays(5));
        Borrowing active = Borrowing.builder()
                .userId(testUser.getUserId())
                .bookId(testBook.getBookId())
                .dueDate(futureDate)
                .status("borrowed")
                .build();
        borrowingDAO.create(active); // Not Overdue

        // 3. Returned Borrowing (Overdue tapi sudah dikembalikan)
        Borrowing returned = Borrowing.builder()
                .userId(testUser.getUserId())
                .bookId(testBook.getBookId())
                .dueDate(overdueDate)
                .status("returned")
                .returnDate(new Timestamp(System.currentTimeMillis()))
                .build();
        borrowingDAO.create(returned); // Returned (tidak seharusnya masuk list)

        // ACT
        List<Borrowing> overdueList = borrowingDAO.findOverdueBorrowings();

        // ASSERT
        // Hanya yang Overdue DAN statusnya BUKAN returned/lost yang harusnya masuk.
        // Asumsi DAO hanya mencari yang return_date = NULL AND due_date < NOW()
        assertThat(overdueList).hasSize(1);
        assertThat(overdueList.get(0).getDueDate()).isBefore(new Timestamp(System.currentTimeMillis()));
        assertThat(overdueList.get(0).getReturnDate()).isNull();
    }

    // -------------------------------------------------------------------------
    // HELPER METHODS
    // -------------------------------------------------------------------------

    private User createTestUser() {
        return User.builder()
                .username("user_" + System.currentTimeMillis() + "_" + faker.number().digits(4))
                .email(IndonesianFakerHelper.generateIndonesianEmail())
                .fullName(IndonesianFakerHelper.generateIndonesianName())
                .phone(IndonesianFakerHelper.generateIndonesianPhone())
                .role("member")
                .status("active")
                .build();
    }

    private Book createTestBook() {
        // Menggunakan ISBN yang pendek untuk menghindari error VARCHAR(20)
        String uniqueId = String.valueOf(System.currentTimeMillis()).substring(8);
        return Book.builder()
                .isbn("978DAO" + uniqueId + faker.number().digits(4))
                .title("Buku DAO Test - " + faker.book().title())
                .authorId(1)
                .publisherId(1)
                .categoryId(1)
                .publicationYear(2023)
                .pages(300)
                .language("Indonesia")
                .description("Buku untuk testing DAO")
                .totalCopies(5)
                .availableCopies(5)
                .price(new BigDecimal("50000.00"))
                .location("Rak Test-DAO")
                .status("available")
                .build();
    }

    private Borrowing createBorrowing(Integer userId, Integer bookId, int days) {
        return Borrowing.builder()
                .userId(userId)
                .bookId(bookId)
                .dueDate(Timestamp.valueOf(LocalDateTime.now().plusDays(days)))
                .status("borrowed")
                .build();
    }

    private Borrowing createAndSaveBorrowing() throws SQLException {
        Borrowing b = createBorrowing(testUser.getUserId(), testBook.getBookId(), 7);
        return borrowingDAO.create(b);
    }
}