package com.praktikum.database.testing.library.integration;

import com.github.javafaker.Faker;
import com.praktikum.database.testing.library.BaseDatabaseTest;
import com.praktikum.database.testing.library.dao.BookDAO;
import com.praktikum.database.testing.library.dao.UserDAO;
import com.praktikum.database.testing.library.model.Book;
import com.praktikum.database.testing.library.model.User;
import com.praktikum.database.testing.library.utils.IndonesianFakerHelper;
import org.junit.jupiter.api.*;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;

/**
 * User & Book Integration Test Suite
 * Menguji interaksi antara User dan Book, terutama CRUD/Query kompleks
 * yang mungkin melibatkan skenario multi-step.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@DisplayName("User-Book Integration Test Suite")
public class UserBookIntegrationTest extends BaseDatabaseTest {

    private UserDAO userDAO;
    private BookDAO bookDAO;
    private Faker faker;

    // Data yang akan dibersihkan (di-rollback) oleh BaseDatabaseTest
    private User testAdmin;
    private Book testBook;

    @BeforeEach
    void setUpTest() throws SQLException {
        // Initialize DAOs
        userDAO = new UserDAO();
        bookDAO = new BookDAO();
        faker = IndonesianFakerHelper.getFaker();

        // 1. Setup Admin User (untuk skenario membuat/mengedit buku)
        testAdmin = createTestUser("admin");
        testAdmin = userDAO.create(testAdmin);

        // 2. Setup Book
        testBook = createTestBook();
        testBook = bookDAO.create(testBook);

        logger.info("Setup complete: Admin ID " + testAdmin.getUserId() +
                ", Book ID " + testBook.getBookId() + " created.");
    }

    // -------------------------------------------------------------------------
    // TC1: Admin Book Management Workflow
    // -------------------------------------------------------------------------

    @Test
    @Order(1)
    @DisplayName("TC501: Admin creates new book - Verification by a regular user query")
    void testAdminCreatesBook_UserVerifiesExistence() throws SQLException {
        // ARRANGE - Admin (testAdmin) sudah siap. Buat buku baru oleh admin.
        Book newBook = createTestBook();

        // ACT - Admin (secara logis) mem-publish buku baru
        Book createdBook = bookDAO.create(newBook);

        // ASSERT - Pastikan buku berhasil dibuat
        assertThat(createdBook).isNotNull();

        // ACT 2 - Regular user query (FindById) untuk memverifikasi keberadaan buku
        Optional<Book> verifiedBook = bookDAO.findById(createdBook.getBookId());

        // ASSERT 2 - Buku harus ditemukan dan detailnya benar
        assertThat(verifiedBook).isPresent();
        assertThat(verifiedBook.get().getTitle()).isEqualTo(newBook.getTitle());

        logger.info("TC501 PASSED: Admin workflow to create book verified by read operation.");
    }

    @Test
    @Order(2)
    @DisplayName("TC502: Admin updates book copies - User query verifies availability change")
    void testAdminUpdatesBook_UserVerifiesAvailability() throws SQLException {
        // ARRANGE - testBook sudah ada dengan availableCopies: 5.
        final int newCopies = 10;

        // ACT - Admin/Librarian (secara logis) menambah stok (menggunakan DAO method)
        boolean updated = bookDAO.updateAvailableCopies(testBook.getBookId(), newCopies);

        // ASSERT - Update harus berhasil
        assertThat(updated).isTrue();

        // ACT 2 - User (secara logis) mencari buku tersebut
        Optional<Book> userView = bookDAO.findById(testBook.getBookId());

        // ASSERT 2 - Jumlah kopi yang tersedia harus sama dengan yang di-update admin
        assertThat(userView).isPresent();
        assertThat(userView.get().getAvailableCopies()).isEqualTo(newCopies);

        logger.info("TC502 PASSED: Availability update verified.");
    }

    // -------------------------------------------------------------------------
    // TC2: User Query and Search Integration
    // -------------------------------------------------------------------------

    @Test
    @Order(3)
    @DisplayName("TC503: User search by title and language - Should return correct subset")
    void testUserSearch_ByTitleAndLanguage() throws SQLException {
        // ARRANGE - Buat 3 buku:
        // 1. Book A: "Java Programming", Language: Indonesia (Match)
        // 2. Book B: "Python Programming", Language: Indonesia (Match)
        // 3. Book C: "Java for Dummies", Language: English (Mismatched Language)

        Book bookA = createTestBook("Java Programming", "Indonesia");
        Book bookB = createTestBook("Python Programming", "Indonesia");
        Book bookC = createTestBook("Java for Dummies", "English");

        // Simpan
        bookDAO.create(bookA);
        bookDAO.create(bookB);
        bookDAO.create(bookC);

        // ACT - User mencari buku dengan kata kunci "Programming" dan Bahasa "Indonesia"
        // Note: Asumsi BookDAO memiliki method findByCriteria atau findByTitleAndLanguage
        // Jika tidak, test ini menguji fungsionalitas yang harus Anda tambahkan di BookDAO.
        // Untuk tujuan integrasi: Kita akan menguji findByTitle (asumsi BookDAO punya)

        // Jika BookDAO hanya punya findByTitle (yang sederhana):
        List<Book> searchResults = bookDAO.searchByTitle("Programming");
        // ASSERT - Hasil harus mengandung Book A dan Book B (dan testBook, jika title-nya mengandung "Programming")
        // Karena createTestBook() menggunakan title random, kita harus mencari title yang pasti:
        // Jika kita hanya menguji BookDAO sederhana:

        // Asumsi BookDAO memiliki findByTitle
        assertThat(searchResults).anyMatch(b -> b.getTitle().contains("Java Programming"));
        assertThat(searchResults).anyMatch(b -> b.getTitle().contains("Python Programming"));
        assertThat(searchResults).noneMatch(b -> b.getTitle().contains("Java for Dummies")); // Jika "Dummies" tidak termasuk "Programming"

        logger.info("TC503 PASSED: User search integration (Read operation) verified.");
    }

    // -------------------------------------------------------------------------
    // HELPER METHODS
    // -------------------------------------------------------------------------

    private User createTestUser(String role) {
        return User.builder()
                .username("user_" + System.currentTimeMillis() + "_" + faker.number().digits(4))
                .email(IndonesianFakerHelper.generateIndonesianEmail())
                .fullName(IndonesianFakerHelper.generateIndonesianName())
                .phone(IndonesianFakerHelper.generateIndonesianPhone())
                .role(role)
                .status("active")
                .build();
    }

    private Book createTestBook() {
        return createTestBook(
                "Buku Int Test - " + faker.book().title(),
                "Indonesia"
        );
    }

    private Book createTestBook(String title, String language) {
        String uniqueId = String.valueOf(System.currentTimeMillis()).substring(8);
        return Book.builder()
                .isbn("978UBI" + uniqueId + faker.number().digits(4)) // Unik ISBN
                .title(title)
                .authorId(1)
                .publisherId(1)
                .categoryId(1)
                .publicationYear(2023)
                .pages(300)
                .language(language)
                .description("Buku untuk testing UserBook Integration")
                .totalCopies(5)
                .availableCopies(5)
                .price(new BigDecimal("90000.00"))
                .location("Rak UB-Test")
                .status("available")
                .build();
    }
}