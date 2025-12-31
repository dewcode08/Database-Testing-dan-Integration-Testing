package com.praktikum.database.testing.library.service;

import com.praktikum.database.testing.library.dao.BorrowingDAO;
import com.praktikum.database.testing.library.dao.BookDAO;
import com.praktikum.database.testing.library.dao.UserDAO;
import com.praktikum.database.testing.library.model.Book;
import com.praktikum.database.testing.library.model.Borrowing;
import com.praktikum.database.testing.library.model.User;
import java.util.logging.Logger;

import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

public class BorrowingService {

    // Inisialisasi Logger JUL
    private static final Logger logger = Logger.getLogger(BorrowingService.class.getName());

    // DAO dependencies
    private final UserDAO userDAO;
    private final BookDAO bookDAO;
    private final BorrowingDAO borrowingDAO;

    /**
     * Constructor default - initialize semua DAO
     */
    public BorrowingService() {
        this.userDAO = new UserDAO();
        this.bookDAO = new BookDAO();
        this.borrowingDAO = new BorrowingDAO();
    }

    /**
     * Constructor dengan dependency injection (untuk testing)
     * @param userDAO UserDAO instance
     * @param bookDAO BookDAO instance
     * @param borrowingDAO BorrowingDAO instance
     */
    public BorrowingService(UserDAO userDAO, BookDAO bookDAO, BorrowingDAO borrowingDAO) {
        this.userDAO = userDAO;
        this.bookDAO = bookDAO;
        this.borrowingDAO = borrowingDAO;
    }

    /**
     * Memproses peminjaman buku dengan validasi lengkap
     * @param userId ID user yang meminjam
     * @param bookId ID buku yang dipinjam
     * @param borrowDays Jumlah hari peminjaman
     * @return Borrowing object yang berhasil dibuat
     * @throws SQLException jika operasi database gagal
     * @throws IllegalArgumentException jika data tidak valid
     * @throws IllegalStateException jika business rules dilanggar
     */
    public Borrowing borrowBook(Integer userId, Integer bookId, int borrowDays) throws SQLException {
        logger.info("Memproses peminjaman buku - User: " + userId + ", Book: " + bookId);

        // STEP 1: Validasi user exists dan active
        Optional<User> optionalUser = userDAO.findById(userId);
        if (optionalUser.isEmpty()) {
            logger.warning("User tidak ditemukan dengan ID: " + userId); // Menggunakan logger.warning
            throw new IllegalArgumentException("User tidak ditemukan dengan ID: " + userId);
        }

        User user = optionalUser.get();

        // STEP 2: Validasi user status harus active
        if (!"active".equals(user.getStatus())) {
            logger.warning("User account tidak active. Status: " + user.getStatus()); // Menggunakan logger.warning
            throw new IllegalStateException("User account tidak active. Status: " + user.getStatus());
        }

        // STEP 3: Validasi book exists
        Optional<Book> optionalBook = bookDAO.findById(bookId);
        if (optionalBook.isEmpty()) {
            logger.warning("Buku tidak ditemukan dengan ID: " + bookId); // Menggunakan logger.warning
            throw new IllegalArgumentException("Buku tidak ditemukan dengan ID: " + bookId);
        }

        Book book = optionalBook.get();

        // STEP 4: Validasi book available untuk dipinjam
        if (book.getAvailableCopies() <= 0) {
            logger.warning("Tidak ada kopi yang tersedia untuk buku ini"); // Menggunakan logger.warning
            throw new IllegalStateException("Tidak ada kopi yang tersedia untuk buku ini");
        }

        // STEP 5: Validasi user tidak melebihi batas peminjaman
        int activeBorrowings = borrowingDAO.countActiveBorrowingsByUser(userId);
        if (activeBorrowings >= 5) { // Batas maksimal 5 buku
            logger.warning("User sudah mencapai batas peminjaman: " + activeBorrowings + " buku"); // Menggunakan logger.warning
            throw new IllegalStateException("User sudah mencapai batas peminjaman: " + activeBorrowings + " buku");
        }

        // STEP 6: Decrease available copies di buku
        boolean decreased = bookDAO.decreaseAvailableCopies(bookId);
        if (!decreased) {
            logger.severe("Gagal mengurangi available copies untuk buku ID: " + bookId); // Menggunakan logger.severe
            throw new IllegalStateException("Gagal mengurangi available copies");
        }

        // STEP 7: Create borrowing record
        Timestamp dueDate = Timestamp.valueOf(LocalDateTime.now().plusDays(borrowDays));
        Borrowing borrowing = Borrowing.builder()
                .userId(userId)
                .bookId(bookId)
                .dueDate(dueDate)
                .status("Borrowed")
                .notes("Dipinjam via BorrowingService - " + borrowDays + " hari")
                .build();

        Borrowing createdBorrowing = borrowingDAO.create(borrowing);

        logger.info("Peminjaman berhasil - Borrowing ID: " + createdBorrowing.getBorrowingId());
        return createdBorrowing;
    }

    /**
     * Memproses pengembalian buku yang dipinjam
     * @param borrowingID ID borrowing record yang akan dikembalikan
     * @return true jika pengembalian berhasil
     * @throws SQLException jika operasi database gagal
     * @throws IllegalArgumentException jika borrowing tidak ditemukan
     * @throws IllegalStateException jika buku sudah dikembalikan
     */
    public boolean returnBook(Integer borrowingID) throws SQLException {
        logger.info("Memproses pengembalian buku - Borrowing ID: " + borrowingID);

        // STEP 1: Validasi borrowing exists
        Optional<Borrowing> optionalBorrowing = borrowingDAO.findById(borrowingID);
        if (optionalBorrowing.isEmpty()) {
            logger.warning("Borrowing record tidak ditemukan dengan ID: " + borrowingID); // Menggunakan logger.warning
            throw new IllegalArgumentException("Borrowing record tidak ditemukan dengan ID: " + borrowingID);
        }

        Borrowing borrowing = optionalBorrowing.get();

        // STEP 2: Validasi buku belum dikembalikan
        if (borrowing.getReturnDate() != null) {
            logger.warning("Buku sudah dikembalikan sebelumnya"); // Menggunakan logger.warning
            throw new IllegalStateException("Buku sudah dikembalikan");
        }

        // STEP 3: Update return date di borrowing record
        Timestamp returnDate = new Timestamp(System.currentTimeMillis());
        boolean updated = borrowingDAO.returnBook(borrowingID, returnDate);

        if (!updated) {
            logger.severe("Gagal update return date untuk borrowing ID: " + borrowingID); // Menggunakan logger.severe
            throw new IllegalStateException("Gagal update return date");
        }

        // STEP 4: Increase available copies di buku
        Integer bookId = borrowing.getBookId();
        boolean increased = bookDAO.increaseAvailableCopies(bookId);

        if (!increased) {
            logger.severe("Gagal menambah available copies untuk buku ID: " + bookId); // Menggunakan logger.severe
            throw new IllegalStateException("Gagal menambah available copies");
        }

        logger.info("Pengembalian berhasil - Book ID: " + bookId);
        return true;
    }

    /**
     * Memeriksa apakah user bisa meminjam buku tertentu
     * @param userId ID user yang akan meminjam
     * @param bookId ID buku yang akan dipinjam
     * @return true jika user bisa meminjam buku tersebut
     * @throws SQLException jika operasi database gagal
     */
    public boolean canUserBorrowBook(Integer userId, Integer bookId) throws SQLException {
        // STEP 1: Check user exists dan active
        Optional<User> user = userDAO.findById(userId);
        if (user.isEmpty() || !"active".equals(user.get().getStatus())) {
            return false;
        }

        // STEP 2: Check book exists dan available
        Optional<Book> book = bookDAO.findById(bookId);
        if (book.isEmpty() || book.get().getAvailableCopies() <= 0) {
            return false;
        }

        // STEP 3: Check user tidak melebihi batas peminjaman
        int activeBorrowings = borrowingDAO.countActiveBorrowingsByUser(userId);
        if (activeBorrowings >= 5) {
            return false;
        }

        return true;
    }

    /**
     * Menghitung denda untuk borrowing yang overdue
     * @param borrowingID ID borrowing record
     * @return jumlah denda yang harus dibayar
     * @throws SQLException jika operasi database gagal
     */
    public double calculateFine(Integer borrowingID) throws SQLException {
        Optional<Borrowing> optionalBorrowing = borrowingDAO.findById(borrowingID);

        if (optionalBorrowing.isEmpty()) {
            throw new IllegalArgumentException("Borrowing record tidak ditemukan");
        }

        Borrowing borrow = optionalBorrowing.get();

        // Jika sudah dikembalikan, return existing fine amount (jika ada)
        if (borrow.getReturnDate() != null) {
            return borrow.getFineAmount() != null ? borrow.getFineAmount().doubleValue() : 0.0;
        }

        // Jika belum overdue, tidak ada denda
        if (borrow.getDueDate().after(new Timestamp(System.currentTimeMillis()))) {
            return 0.0;
        }

        // Hitung denda: 5000 per hari keterlambatan
        long overdueMillis = System.currentTimeMillis() - borrow.getDueDate().getTime();
        long overdueDays = overdueMillis / (1000L * 60 * 60 * 24);

        // Pastikan overdueDays minimal 1 jika sudah melewati due date
        if (overdueDays < 1) {
            overdueDays = 1;
        }

        double fine = overdueDays * 5000.0; // 5000 per hari

        logger.info("Denda dihitung - Borrowing ID: " + borrowingID + ", Denda: " + fine);
        return fine;
    }

    /**
     * Mendapatkan active borrowings untuk user tertentu
     * @param userId ID user
     * @return List of active borrowing records
     * @throws SQLException jika operasi database gagal
     */
    public List<Borrowing> getUserActiveBorrowings(Integer userId) throws SQLException {
        return borrowingDAO.findByUserId(userId)
                .stream()
                .filter(borrowing -> borrowing.getReturnDate() == null) // Filter yang belum dikembalikan
                .collect(Collectors.toList());
    }

    /**
     * Mendapatkan borrowing history untuk user tertentu
     * @param userId ID user
     * @return List of semua borrowing records user
     * @throws SQLException jika operasi database gagal
     */
    public List<Borrowing> getUserBorrowingHistory(Integer userId) throws SQLException {
        return borrowingDAO.findByUserId(userId);
    }

    /**
     * Update status borrowing menjadi overdue jika melewati due_date
     * * Method ini bisa dijalankan periodically (e.g., via scheduler)
     * @throws SQLException jika operasi database gagal
     */
    public void updateOverdueStatus() throws SQLException {
        logger.info("Memperbarui status overdue borrowings...");

        List<Borrowing> overdueBorrowings = borrowingDAO.findOverdueBorrowings();

        for (Borrowing overdue : overdueBorrowings) {
            if (!"overdue".equals(overdue.getStatus())) { // Hanya update yang statusnya belum 'overdue'

                // 1. Calculate dan update fine amount
                double fine = calculateFine(overdue.getBorrowingId());
                borrowingDAO.updateFineAmount(overdue.getBorrowingId(), fine);

                // 2. Update status ke 'overdue'
                borrowingDAO.updateStatus(overdue.getBorrowingId(), "overdue");

                logger.info("Updated to overdue - Borrowing ID: " + overdue.getBorrowingId() + ", Fine: " + fine);
            }
        }

        logger.info("Overdue status update completed - Total: " + overdueBorrowings.size() + " records checked.");
    }
}