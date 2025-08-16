import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

public class HotelApp {

    public static void main(String[] args) {
        new App().run();
    }

    // ------------------- App (CLI) -------------------
    static class App {
        private final Scanner in = new Scanner(System.in);
        private final HotelRepository repo = new HotelRepository("rooms.csv", "reservations.csv");
        private final HotelService service = new HotelService(repo, new PaymentGateway());

        void run() {
            splash();
            ensureSampleRooms();

            boolean running = true;
            while (running) {
                menu();
                String choice = in.nextLine().trim();
                switch (choice) {
                    case "1" -> handleSearch();
                    case "2" -> handleBook();
                    case "3" -> handleCancel();
                    case "4" -> handleViewReservation();
                    case "5" -> handleListRooms();
                    case "0" -> {
                        System.out.println("Bye! Thanks for using the Hotel App.");
                        running = false;
                    }
                    default -> System.out.println("Invalid option.");
                }
                pause();
            }
        }

        private void splash() {
            System.out.println("=======================================");
            System.out.println("        HOTEL RESERVATION SYSTEM       ");
            System.out.println("=======================================");
        }

        private void menu() {
            System.out.println("\nWhat do you want to do?");
            System.out.println("1) Search rooms");
            System.out.println("2) Book a room");
            System.out.println("3) Cancel a reservation");
            System.out.println("4) View reservation details");
            System.out.println("5) List all rooms");
            System.out.println("0) Exit");
            System.out.print("Choose: ");
        }

        private void ensureSampleRooms() {
            try {
                if (!Files.exists(Path.of(repo.roomsPath))) {
                    System.out.println("No rooms file found. Creating sample rooms...");
                    repo.saveRooms(Arrays.asList(
                            new Room(101, RoomType.STANDARD, 2500.0),
                            new Room(102, RoomType.STANDARD, 2500.0),
                            new Room(201, RoomType.DELUXE, 4200.0),
                            new Room(202, RoomType.DELUXE, 4200.0),
                            new Room(301, RoomType.SUITE, 7800.0)
                    ));
                }
            } catch (Exception e) {
                System.out.println("Failed to initialize rooms: " + e.getMessage());
            }
        }

        private void handleSearch() {
            System.out.println("\n-- Search Rooms --");
            RoomType type = askRoomType();
            LocalDate inDate = askDate("Check-in (yyyy-MM-dd): ");
            LocalDate outDate = askDate("Check-out (yyyy-MM-dd): ");
            if (!validateDateRange(inDate, outDate)) return;

            List<Room> available = service.searchAvailableRooms(type, inDate, outDate);
            if (available.isEmpty()) {
                System.out.println("No rooms available for the selected category and dates.");
            } else {
                System.out.println("Available rooms:");
                for (Room r : available) {
                    System.out.printf(" - Room %d | %s | ₹%.2f/night%n", r.number, r.type, r.pricePerNight);
                }
            }
        }

        private void handleBook() {
            System.out.println("\n-- Book Room --");
            RoomType type = askRoomType();
            LocalDate inDate = askDate("Check-in (yyyy-MM-dd): ");
            LocalDate outDate = askDate("Check-out (yyyy-MM-dd): ");
            if (!validateDateRange(inDate, outDate)) return;

            List<Room> available = service.searchAvailableRooms(type, inDate, outDate);
            if (available.isEmpty()) {
                System.out.println("No rooms available. Try different dates or category.");
                return;
            }
            System.out.println("Available rooms:");
            for (Room r : available) {
                System.out.printf(" - Room %d | %s | ₹%.2f/night%n", r.number, r.type, r.pricePerNight);
            }
            System.out.print("Enter room number to book: ");
            int roomNo = intInput();

            Optional<Room> chosen = available.stream().filter(r -> r.number == roomNo).findFirst();
            if (chosen.isEmpty()) {
                System.out.println("That room isn't in the list above.");
                return;
            }
            System.out.print("Your name: ");
            String name = in.nextLine().trim();

            System.out.println("Enter mock card number (16 digits, not validated much): ");
            String card = in.nextLine().trim();

            try {
                Reservation res = service.bookRoom(name, roomNo, inDate, outDate, card);
                System.out.println("\nBooking confirmed!");
                System.out.println(res.pretty());
            } catch (HotelException ex) {
                System.out.println("Booking failed: " + ex.getMessage());
            }
        }

        private void handleCancel() {
            System.out.println("\n-- Cancel Reservation --");
            System.out.print("Enter Reservation ID: ");
            String id = in.nextLine().trim();
            try {
                Reservation res = service.cancelReservation(id);
                System.out.println("Reservation cancelled.");
                System.out.println(res.pretty());
            } catch (HotelException ex) {
                System.out.println("Cancel failed: " + ex.getMessage());
            }
        }

        private void handleViewReservation() {
            System.out.println("\n-- View Reservation --");
            System.out.print("Enter Reservation ID: ");
            String id = in.nextLine().trim();
            Optional<Reservation> res = service.getReservation(id);
            if (res.isPresent()) {
                System.out.println(res.get().pretty());
            } else {
                System.out.println("Reservation not found.");
            }
        }

        private void handleListRooms() {
            System.out.println("\n-- Rooms --");
            for (Room r : repo.loadRooms()) {
                System.out.printf("Room %d | %s | ₹%.2f/night%n", r.number, r.type, r.pricePerNight);
            }
        }

        private RoomType askRoomType() {
            System.out.println("Room categories: 1) STANDARD  2) DELUXE  3) SUITE");
            while (true) {
                System.out.print("Choose (1-3): ");
                String s = in.nextLine().trim();
                switch (s) {
                    case "1": return RoomType.STANDARD;
                    case "2": return RoomType.DELUXE;
                    case "3": return RoomType.SUITE;
                    default: System.out.println("Try 1-3.");
                }
            }
        }

        private LocalDate askDate(String label) {
            DateTimeFormatter f = DateTimeFormatter.ofPattern("yyyy-MM-dd");
            while (true) {
                System.out.print(label);
                String s = in.nextLine().trim();
                try {
                    return LocalDate.parse(s, f);
                } catch (Exception e) {
                    System.out.println("Bad date format. Use yyyy-MM-dd.");
                }
            }
        }

        private boolean validateDateRange(LocalDate inDate, LocalDate outDate) {
            if (!outDate.isAfter(inDate)) {
                System.out.println("Check-out must be after check-in.");
                return false;
            }
            if (inDate.isBefore(LocalDate.now())) {
                System.out.println("Check-in cannot be in the past.");
                return false;
            }
            return true;
        }

        private int intInput() {
            try {
                return Integer.parseInt(in.nextLine().trim());
            } catch (Exception e) {
                return -1;
            }
        }

        private void pause() {
            System.out.println("\nPress ENTER to continue...");
            in.nextLine();
        }
    }

    // ------------------- Domain -------------------

    enum RoomType {
        STANDARD, DELUXE, SUITE
    }

    enum ReservationStatus {
        ACTIVE, CANCELLED
    }

    static class Room {
        int number;
        RoomType type;
        double pricePerNight;

        Room(int number, RoomType type, double pricePerNight) {
            this.number = number;
            this.type = type;
            this.pricePerNight = pricePerNight;
        }

        static Room fromCsv(String line) {
            // number,type,price
            String[] p = line.split(",", -1);
            int n = Integer.parseInt(p[0].trim());
            RoomType t = RoomType.valueOf(p[1].trim());
            double price = Double.parseDouble(p[2].trim());
            return new Room(n, t, price);
        }

        String toCsv() {
            return number + "," + type + "," + pricePerNight;
        }
    }

    static class Reservation {
        String id;
        String customerName;
        int roomNumber;
        LocalDate checkIn;
        LocalDate checkOut;
        double totalPrice;
        ReservationStatus status;
        LocalDateTime createdAt;

        Reservation(String id, String customerName, int roomNumber, LocalDate checkIn, LocalDate checkOut,
                    double totalPrice, ReservationStatus status, LocalDateTime createdAt) {
            this.id = id;
            this.customerName = customerName;
            this.roomNumber = roomNumber;
            this.checkIn = checkIn;
            this.checkOut = checkOut;
            this.totalPrice = totalPrice;
            this.status = status;
            this.createdAt = createdAt;
        }

        static Reservation fromCsv(String line) {
            // id,customer,room,checkIn,checkOut,total,status,createdAt
            String[] p = line.split(",", -1);
            return new Reservation(
                    p[0],
                    p[1],
                    Integer.parseInt(p[2]),
                    LocalDate.parse(p[3]),
                    LocalDate.parse(p[4]),
                    Double.parseDouble(p[5]),
                    ReservationStatus.valueOf(p[6]),
                    LocalDateTime.parse(p[7])
            );
        }

        String toCsv() {
            return String.join(",",
                    id,
                    safe(customerName),
                    String.valueOf(roomNumber),
                    checkIn.toString(),
                    checkOut.toString(),
                    String.valueOf(totalPrice),
                    status.name(),
                    createdAt.toString()
            );
        }

        private String safe(String s) {
            return s.replace(",", " "); // primitive CSV escaping
        }

        boolean overlaps(LocalDate in, LocalDate out) {
            // date ranges [checkIn, checkOut) and [in, out) overlap if in < checkOut && checkIn < out
            return in.isBefore(this.checkOut) && this.checkIn.isBefore(out);
        }

        String pretty() {
            return """
                    ---------------------------------------
                    Reservation ID : %s
                    Name           : %s
                    Room           : %d
                    Check-in       : %s
                    Check-out      : %s
                    Nights         : %d
                    Total Amount   : ₹%.2f
                    Status         : %s
                    Created At     : %s
                    ---------------------------------------
                    """.formatted(
                    id, customerName, roomNumber, checkIn, checkOut,
                    Duration.between(checkIn.atStartOfDay(), checkOut.atStartOfDay()).toDays(),
                    totalPrice, status, createdAt.withNano(0)
            );
        }
    }

    // ------------------- Repository (File I/O) -------------------

    static class HotelRepository {
        final String roomsPath;
        final String reservationsPath;

        HotelRepository(String roomsPath, String reservationsPath) {
            this.roomsPath = roomsPath;
            this.reservationsPath = reservationsPath;
        }

        List<Room> loadRooms() {
            try {
                if (!Files.exists(Path.of(roomsPath))) return new ArrayList<>();
                List<String> lines = Files.readAllLines(Path.of(roomsPath));
                List<Room> rooms = new ArrayList<>();
                for (String l : lines) {
                    l = l.trim();
                    if (l.isEmpty() || l.startsWith("#")) continue;
                    rooms.add(Room.fromCsv(l));
                }
                return rooms;
            } catch (IOException e) {
                throw new RuntimeException("Failed to read rooms: " + e.getMessage(), e);
            }
        }

        void saveRooms(List<Room> rooms) {
            List<String> lines = new ArrayList<>();
            lines.add("# number,type,pricePerNight");
            for (Room r : rooms) lines.add(r.toCsv());
            try {
                Files.write(Path.of(roomsPath), lines);
            } catch (IOException e) {
                throw new RuntimeException("Failed to write rooms: " + e.getMessage(), e);
            }
        }

        List<Reservation> loadReservations() {
            try {
                if (!Files.exists(Path.of(reservationsPath))) return new ArrayList<>();
                List<String> lines = Files.readAllLines(Path.of(reservationsPath));
                List<Reservation> res = new ArrayList<>();
                for (String l : lines) {
                    l = l.trim();
                    if (l.isEmpty() || l.startsWith("#")) continue;
                    res.add(Reservation.fromCsv(l));
                }
                return res;
            } catch (IOException e) {
                throw new RuntimeException("Failed to read reservations: " + e.getMessage(), e);
            }
        }

        void saveReservations(List<Reservation> reservations) {
            List<String> lines = new ArrayList<>();
            lines.add("# id,customer,room,checkIn,checkOut,total,status,createdAt");
            for (Reservation r : reservations) lines.add(r.toCsv());
            try {
                Files.write(Path.of(reservationsPath), lines);
            } catch (IOException e) {
                throw new RuntimeException("Failed to write reservations: " + e.getMessage(), e);
            }
        }
    }

    // ------------------- Service (Business logic) -------------------

    static class HotelService {
        private final HotelRepository repo;
        private final PaymentGateway payment;
        private final AtomicLong counter = new AtomicLong(System.currentTimeMillis());

        HotelService(HotelRepository repo, PaymentGateway payment) {
            this.repo = repo;
            this.payment = payment;
        }

        List<Room> searchAvailableRooms(RoomType type, LocalDate in, LocalDate out) {
            List<Room> rooms = repo.loadRooms().stream()
                    .filter(r -> r.type == type)
                    .sorted(Comparator.comparingInt(r -> r.number))
                    .collect(Collectors.toList());

            List<Reservation> reservations = repo.loadReservations();
            Set<Integer> busy = reservations.stream()
                    .filter(r -> r.status == ReservationStatus.ACTIVE && r.overlaps(in, out))
                    .map(r -> r.roomNumber)
                    .collect(Collectors.toSet());

            return rooms.stream()
                    .filter(r -> !busy.contains(r.number))
                    .collect(Collectors.toList());
        }

        Reservation bookRoom(String customer, int roomNumber, LocalDate in, LocalDate out, String cardNumber) {
            if (!out.isAfter(in)) throw new HotelException("Invalid date range.");

            // Verify room exists
            List<Room> rooms = repo.loadRooms();
            Room room = rooms.stream().filter(r -> r.number == roomNumber).findFirst()
                    .orElseThrow(() -> new HotelException("Room not found."));

            // Check availability
            List<Reservation> all = repo.loadReservations();
            boolean conflict = all.stream()
                    .filter(r -> r.roomNumber == roomNumber && r.status == ReservationStatus.ACTIVE)
                    .anyMatch(r -> r.overlaps(in, out));
            if (conflict) throw new HotelException("Room is not available for those dates.");

            long nights = Duration.between(in.atStartOfDay(), out.atStartOfDay()).toDays();
            double total = nights * room.pricePerNight;

            // Simulate payment
            PaymentResult pay = payment.charge(cardNumber, total);
            if (!pay.success) {
                throw new HotelException("Payment failed: " + pay.message);
            }

            String id = "R" + counter.incrementAndGet();
            Reservation res = new Reservation(
                    id, customer, roomNumber, in, out, total, ReservationStatus.ACTIVE, LocalDateTime.now()
            );

            all.add(res);
            repo.saveReservations(all);
            return res;
        }

        Reservation cancelReservation(String id) {
            List<Reservation> all = repo.loadReservations();
            Reservation res = all.stream().filter(r -> r.id.equals(id)).findFirst()
                    .orElseThrow(() -> new HotelException("Reservation not found."));

            if (res.status == ReservationStatus.CANCELLED) {
                throw new HotelException("Already cancelled.");
            }
            // simple rule: full refund if cancelled 48h before check-in, else no refund (just a demo)
            boolean refundable = LocalDateTime.now().isBefore(res.checkIn.atStartOfDay().minusHours(48));
            if (refundable) {
                // simulate refund (not tracked further)
                payment.refund("****", res.totalPrice);
                System.out.println("(Refund simulated: ₹" + String.format("%.2f", res.totalPrice) + ")");
            } else {
                System.out.println("(No refund per simple demo policy)");
            }

            res.status = ReservationStatus.CANCELLED;
            repo.saveReservations(all);
            return res;
        }

        Optional<Reservation> getReservation(String id) {
            return repo.loadReservations().stream().filter(r -> r.id.equals(id)).findFirst();
        }
    }

    // ------------------- Payment Simulation -------------------

    static class PaymentGateway {
        PaymentResult charge(String cardNumber, double amount) {
            // very fake validation
            if (cardNumber == null || cardNumber.length() < 12) {
                return new PaymentResult(false, "Card declined (invalid number).");
            }
            // small chance to fail to feel real
            if (Math.random() < 0.05) {
                return new PaymentResult(false, "Processor error. Try again.");
            }
            System.out.println("Processing payment of ₹" + String.format("%.2f", amount) + " ... OK");
            return new PaymentResult(true, "Approved");
        }

        void refund(String maskedCard, double amount) {
            System.out.println("Processing refund of ₹" + String.format("%.2f", amount) + " to " + maskedCard + " ... OK");
        }
    }

    static class PaymentResult {
        final boolean success;
        final String message;

        PaymentResult(boolean success, String message) {
            this.success = success;
            this.message = message;
        }
    }

    // ------------------- Errors -------------------

    static class HotelException extends RuntimeException {
        HotelException(String msg) { super(msg); }
    }
}
