package com.staybook.staybook.config;

import com.staybook.staybook.booking.Booking;
import com.staybook.staybook.booking.BookingEvent;
import com.staybook.staybook.booking.BookingEventRepository;
import com.staybook.staybook.booking.BookingNight;
import com.staybook.staybook.booking.BookingNightRepository;
import com.staybook.staybook.booking.BookingRepository;
import com.staybook.staybook.booking.BookingSource;
import com.staybook.staybook.booking.BookingStatus;
import com.staybook.staybook.booking.CancelCause;
import com.staybook.staybook.payment.Payment;
import com.staybook.staybook.payment.PaymentMethod;
import com.staybook.staybook.payment.PaymentRepository;
import com.staybook.staybook.payment.PaymentType;
import com.staybook.staybook.payment.Surcharge;
import com.staybook.staybook.payment.SurchargeRepository;
import com.staybook.staybook.pricing.NightPrice;
import com.staybook.staybook.pricing.PricingResult;
import com.staybook.staybook.pricing.PricingService;
import com.staybook.staybook.review.Review;
import com.staybook.staybook.review.ReviewRepository;
import com.staybook.staybook.room.Amenity;
import com.staybook.staybook.room.AmenityRepository;
import com.staybook.staybook.room.Room;
import com.staybook.staybook.room.RoomRepository;
import com.staybook.staybook.room.RoomStatus;
import com.staybook.staybook.room.RoomType;
import com.staybook.staybook.room.RoomTypeImage;
import com.staybook.staybook.room.RoomTypeImageRepository;
import com.staybook.staybook.room.RoomTypeRepository;
import com.staybook.staybook.room.RoomTypeStatus;
import com.staybook.staybook.room.SeasonPrice;
import com.staybook.staybook.room.SeasonPriceRepository;
import com.staybook.staybook.setting.Setting;
import com.staybook.staybook.setting.SettingRepository;
import com.staybook.staybook.user.Role;
import com.staybook.staybook.user.User;
import com.staybook.staybook.user.UserRepository;
import com.staybook.staybook.user.UserStatus;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

@Configuration
@Profile("dev")
public class DevDataInitializer {

    @Bean
    CommandLineRunner seedDevData(
            UserRepository userRepository,
            AmenityRepository amenityRepository,
            SettingRepository settingRepository,
            RoomTypeRepository roomTypeRepository,
            RoomTypeImageRepository roomTypeImageRepository,
            RoomRepository roomRepository,
            SeasonPriceRepository seasonPriceRepository,
            BookingRepository bookingRepository,
            BookingNightRepository bookingNightRepository,
            BookingEventRepository bookingEventRepository,
            PaymentRepository paymentRepository,
            SurchargeRepository surchargeRepository,
            ReviewRepository reviewRepository,
            PricingService pricingService,
            PasswordEncoder encoder,
            Clock clock,
            TransactionTemplate transactionTemplate) {
        return args -> transactionTemplate.executeWithoutResult(status -> {
            LocalDateTime now = LocalDateTime.now(clock);
            LocalDate today = now.toLocalDate();

            Map<String, User> users = seedUsers(userRepository, encoder, now);
            Map<String, Amenity> amenities = seedAmenities(amenityRepository);
            seedSettings(settingRepository);
            Map<String, RoomType> roomTypes = seedRoomTypes(roomTypeRepository, amenities);
            seedRoomTypeImages(roomTypeImageRepository, roomTypes);
            Map<String, Room> rooms = seedRooms(roomRepository, roomTypes);
            seedSeasonPrice(seasonPriceRepository, roomTypes.get("Deluxe"), today);

            seedBookings(
                bookingRepository,
                bookingNightRepository,
                bookingEventRepository,
                paymentRepository,
                surchargeRepository,
                reviewRepository,
                pricingService,
                users,
                rooms,
                now,
                today
            );
        });
    }

    private Map<String, User> seedUsers(UserRepository repository, PasswordEncoder encoder, LocalDateTime now) {
        record UserSeed(String email, String name, String phone, Role role) {}
        List<UserSeed> seeds = List.of(
            new UserSeed("admin@staybook.local", "Chủ khách sạn", "0901000001", Role.ADMIN),
            new UserSeed("staff1@staybook.local", "Lễ tân 1", "0901000002", Role.STAFF),
            new UserSeed("staff2@staybook.local", "Lễ tân 2", "0901000003", Role.STAFF),
            new UserSeed("guest1@staybook.local", "Nguyễn Minh An", "0902000001", Role.GUEST),
            new UserSeed("guest2@staybook.local", "Trần Thu Hà", "0902000002", Role.GUEST)
        );
        Map<String, User> result = new HashMap<>();
        for (UserSeed seed : seeds) {
            User user = repository.findByEmail(seed.email()).orElseGet(() ->
                repository.save(new User(
                    seed.name(), seed.email(), seed.phone(),
                    encoder.encode("Staybook@123"), seed.role(), UserStatus.ACTIVE, now
                ))
            );
            result.put(seed.email(), user);
        }
        return result;
    }

    private Map<String, Amenity> seedAmenities(AmenityRepository repository) {
        List<String> names = List.of(
            "Wi-Fi", "Điều hòa", "TV", "Tủ lạnh", "Bồn tắm", "Ban công", "Bữa sáng", "Chỗ đỗ xe"
        );
        Map<String, Amenity> existing = new HashMap<>();
        for (Amenity a : repository.findAll()) {
            existing.put(a.getName(), a);
        }
        for (String name : names) {
            existing.computeIfAbsent(name, n -> repository.save(new Amenity(n)));
        }
        return existing;
    }

    private void seedSettings(SettingRepository settingRepository) {
        List<Setting> defaults = List.of(
            new Setting("deposit.percent", "30"),
            new Setting("hold.minutes", "30"),
            new Setting("refund.hours", "48"),
            new Setting("checkin.time", "14:00"),
            new Setting("checkout.time", "12:00"),
            new Setting("max.pending.per.guest", "3"),
            new Setting("hotel.name", "StayBook Boutique"),
            new Setting("hotel.address", "123 Nguyễn Huệ, Quận 1, TP. Hồ Chí Minh"),
            new Setting("hotel.phone", "02838001234"),
            new Setting("bank.name", "VCB"),
            new Setting("bank.account", "0000000000"),
            new Setting("bank.holder", "STAYBOOK")
        );
        for (Setting setting : defaults) {
            var existing = settingRepository.findByKey(setting.getKey());
            if (existing.isEmpty()) {
                settingRepository.save(setting);
            } else if ("hold.minutes".equals(setting.getKey()) && "1".equals(existing.get().getValue())) {
                Setting s = existing.get();
                s.setValue("30");
                settingRepository.save(s);
            }
        }
    }

    private Map<String, RoomType> seedRoomTypes(RoomTypeRepository repository, Map<String, Amenity> amenities) {
        record TypeSeed(String name, String description, int maxGuests, int areaM2, String bedType,
                        long basePrice, List<String> amenityNames) {}
        List<TypeSeed> seeds = List.of(
            new TypeSeed("Standard",
                "Phòng tiêu chuẩn ấm cúng với thiết kế tối giản, sàn gỗ ấm và cửa sổ đón sáng tự nhiên. Phù hợp khách công tác hoặc cặp đôi cần không gian yên tĩnh, đầy đủ tiện nghi.",
                2, 22, "1 giường đôi Queen (1m6 × 2m)", 550_000L, List.of("Wi-Fi", "Điều hòa", "TV", "Tủ lạnh")),
            new TypeSeed("Deluxe",
                "Phòng rộng rãi nổi bật với nội thất mây tre đan và ban công riêng ngập tràn ánh sáng tự nhiên. Lựa chọn lý tưởng cho cặp đôi hoặc gia đình nhỏ muốn kỳ nghỉ thư thái.",
                3, 30, "1 giường King (1m8 × 2m) + 1 giường phụ", 850_000L,
                List.of("Wi-Fi", "Điều hòa", "TV", "Tủ lạnh", "Ban công", "Bữa sáng")),
            new TypeSeed("Family",
                "Không gian gia đình thoáng đãng gồm hai giường đôi rộng rãi, khu sinh hoạt thoải mái và ban công hướng vườn xanh mát. Đầy đủ tiện nghi cho nhóm 4–5 người lưu trú dài ngày.",
                5, 42, "2 giường đôi lớn (1m6 × 2m)", 1_250_000L,
                List.of("Wi-Fi", "Điều hòa", "TV", "Tủ lạnh", "Ban công", "Bữa sáng", "Chỗ đỗ xe")),
            new TypeSeed("Suite",
                "Hạng phòng cao cấp nhất với khu tiếp khách riêng biệt, ban công rộng và bồn tắm nằm thư giãn sau vách kính đá sang trọng. Hoàn hảo cho kỳ nghỉ dưỡng riêng tư và đẳng cấp.",
                4, 52, "1 giường King + sofa bed phòng khách", 1_800_000L,
                List.of("Wi-Fi", "Điều hòa", "TV", "Tủ lạnh", "Bồn tắm", "Ban công", "Bữa sáng", "Chỗ đỗ xe"))
        );

        Map<String, RoomType> existing = new HashMap<>();
        for (RoomType rt : repository.findAll()) {
            existing.put(rt.getName(), rt);
        }
        for (TypeSeed seed : seeds) {
            if (!existing.containsKey(seed.name())) {
                RoomType rt = new RoomType(seed.name(), seed.maxGuests(), seed.basePrice(), RoomTypeStatus.ACTIVE);
                Set<Amenity> rtAmenities = new LinkedHashSet<>();
                for (String aName : seed.amenityNames()) {
                    Amenity amenity = amenities.get(aName);
                    if (amenity != null) {
                        rtAmenities.add(amenity);
                    }
                }
                rt.update(seed.name(), seed.description(), seed.maxGuests(), seed.areaM2(),
                    seed.bedType(), seed.basePrice(), 10, rtAmenities);
                existing.put(seed.name(), repository.save(rt));
            }
        }
        return existing;
    }

    private void seedRoomTypeImages(RoomTypeImageRepository repository, Map<String, RoomType> roomTypes) {
        Map<String, String> defaults = Map.of(
            "Standard", "/images/rooms/standard.jpg",
            "Deluxe", "/images/rooms/deluxe.jpg",
            "Family", "/images/rooms/family.jpg",
            "Suite", "/images/rooms/suite.jpg"
        );
        defaults.forEach((name, path) -> {
            RoomType rt = roomTypes.get(name);
            if (rt != null && repository.countByRoomTypeId(rt.getId()) == 0) {
                repository.save(new RoomTypeImage(rt, path, 1));
            }
        });
    }

    private Map<String, Room> seedRooms(RoomRepository repository, Map<String, RoomType> roomTypes) {
        Map<String, Room> existing = new HashMap<>();
        for (Room r : repository.findAll()) {
            existing.put(r.getRoomNumber(), r);
        }
        createRooms(repository, existing, roomTypes.get("Standard"), 1, 101, 106);
        createRooms(repository, existing, roomTypes.get("Deluxe"), 2, 201, 208);
        createRooms(repository, existing, roomTypes.get("Family"), 3, 301, 304);
        createRooms(repository, existing, roomTypes.get("Suite"), 4, 401, 402);
        return existing;
    }

    private void createRooms(RoomRepository repository, Map<String, Room> existing,
                             RoomType type, int floor, int startNum, int endNum) {
        for (int num = startNum; num <= endNum; num++) {
            String roomNumber = String.valueOf(num);
            if (!existing.containsKey(roomNumber)) {
                existing.put(roomNumber, repository.save(new Room(roomNumber, floor, type, RoomStatus.ACTIVE)));
            }
        }
    }

    private void seedSeasonPrice(SeasonPriceRepository repository, RoomType deluxe, LocalDate today) {
        String seasonName = "Cao điểm cuối năm";
        int startYear = (today.getMonthValue() == 1 && today.getDayOfMonth() <= 5)
            ? today.getYear() - 1 : today.getYear();
        LocalDate from = LocalDate.of(startYear, 12, 20);
        LocalDate to = LocalDate.of(startYear + 1, 1, 5);
        boolean exists = repository.findAll().stream().anyMatch(s ->
            s.getRoomType().getId().equals(deluxe.getId()) && s.getName().equals(seasonName));
        if (!exists) {
            repository.save(new SeasonPrice(deluxe, seasonName, from, to, 1_000_000L));
        }
    }

    private void seedBookings(
            BookingRepository bookingRepository,
            BookingNightRepository bookingNightRepository,
            BookingEventRepository bookingEventRepository,
            PaymentRepository paymentRepository,
            SurchargeRepository surchargeRepository,
            ReviewRepository reviewRepository,
            PricingService pricingService,
            Map<String, User> users,
            Map<String, Room> rooms,
            LocalDateTime now,
            LocalDate today) {
        User staff1 = users.get("staff1@staybook.local");
        User guest1 = users.get("guest1@staybook.local");
        User guest2 = users.get("guest2@staybook.local");

        // 1. 2 đặt phòng nhận hôm nay (CONFIRMED)
        createSeedBooking(bookingRepository, bookingNightRepository, bookingEventRepository, paymentRepository,
            surchargeRepository, reviewRepository, pricingService,
            "BK-DEMO-001", guest1, guest1.getFullName(), guest1.getPhone(), guest1.getEmail(),
            rooms.get("101"), today, today.plusDays(2), 2, BookingStatus.CONFIRMED,
            BookingSource.GUEST_ONLINE, now.minusDays(2), staff1, null, null, 0, null, 0, null);

        createSeedBooking(bookingRepository, bookingNightRepository, bookingEventRepository, paymentRepository,
            surchargeRepository, reviewRepository, pricingService,
            "BK-DEMO-002", guest2, guest2.getFullName(), guest2.getPhone(), guest2.getEmail(),
            rooms.get("201"), today, today.plusDays(3), 2, BookingStatus.CONFIRMED,
            BookingSource.GUEST_ONLINE, now.minusDays(3), staff1, null, null, 0, null, 0, null);

        // 2. 1 đặt phòng trả hôm nay (CHECKED_IN)
        createSeedBooking(bookingRepository, bookingNightRepository, bookingEventRepository, paymentRepository,
            surchargeRepository, reviewRepository, pricingService,
            "BK-DEMO-003", guest1, guest1.getFullName(), guest1.getPhone(), guest1.getEmail(),
            rooms.get("102"), today.minusDays(2), today, 2, BookingStatus.CHECKED_IN,
            BookingSource.GUEST_ONLINE, now.minusDays(4), staff1, null, null, 0, null, 0, null);

        // 3. 2 đặt phòng đang ở (CHECKED_IN)
        createSeedBooking(bookingRepository, bookingNightRepository, bookingEventRepository, paymentRepository,
            surchargeRepository, reviewRepository, pricingService,
            "BK-DEMO-004", guest2, guest2.getFullName(), guest2.getPhone(), guest2.getEmail(),
            rooms.get("202"), today.minusDays(1), today.plusDays(2), 3, BookingStatus.CHECKED_IN,
            BookingSource.GUEST_ONLINE, now.minusDays(3), staff1, null, "Nước suối & minibar", 80_000L, null, 0, null);

        createSeedBooking(bookingRepository, bookingNightRepository, bookingEventRepository, paymentRepository,
            surchargeRepository, reviewRepository, pricingService,
            "BK-DEMO-005", null, "Lê Văn Hùng", "0903000005", "hung.le@example.com",
            rooms.get("301"), today.minusDays(1), today.plusDays(1), 4, BookingStatus.CHECKED_IN,
            BookingSource.STAFF_ASSISTED, now.minusDays(1).minusHours(3), staff1, null, null, 0, null, 0, null);

        // 4. 2 chờ xác nhận cọc (1 cái quá 24 giờ để kích hoạt cảnh báo BR-18)
        createSeedBooking(bookingRepository, bookingNightRepository, bookingEventRepository, paymentRepository,
            surchargeRepository, reviewRepository, pricingService,
            "BK-DEMO-006", guest1, guest1.getFullName(), guest1.getPhone(), guest1.getEmail(),
            rooms.get("103"), today.plusDays(2), today.plusDays(4), 2, BookingStatus.AWAITING_CONFIRMATION,
            BookingSource.GUEST_ONLINE, now.minusHours(26), staff1, null, null, 0, null, 0, null);

        createSeedBooking(bookingRepository, bookingNightRepository, bookingEventRepository, paymentRepository,
            surchargeRepository, reviewRepository, pricingService,
            "BK-DEMO-007", guest2, guest2.getFullName(), guest2.getPhone(), guest2.getEmail(),
            rooms.get("203"), today.plusDays(3), today.plusDays(5), 2, BookingStatus.AWAITING_CONFIRMATION,
            BookingSource.GUEST_ONLINE, now.minusHours(2), staff1, null, null, 0, null, 0, null);

        // 5. 1 chờ cọc sắp hết hạn (PENDING_DEPOSIT, còn 5 phút)
        createSeedBooking(bookingRepository, bookingNightRepository, bookingEventRepository, paymentRepository,
            surchargeRepository, reviewRepository, pricingService,
            "BK-DEMO-008", guest1, guest1.getFullName(), guest1.getPhone(), guest1.getEmail(),
            rooms.get("104"), today.plusDays(4), today.plusDays(6), 1, BookingStatus.PENDING_DEPOSIT,
            BookingSource.GUEST_ONLINE, now.minusMinutes(25), staff1, now.plusMinutes(5), null, 0, null, 0, null);

        // 6. 1 hết hạn (EXPIRED)
        createSeedBooking(bookingRepository, bookingNightRepository, bookingEventRepository, paymentRepository,
            surchargeRepository, reviewRepository, pricingService,
            "BK-DEMO-009", guest2, guest2.getFullName(), guest2.getPhone(), guest2.getEmail(),
            rooms.get("105"), today.minusDays(3), today.minusDays(1), 2, BookingStatus.EXPIRED,
            BookingSource.GUEST_ONLINE, now.minusDays(4), staff1, now.minusDays(4).plusMinutes(30), null, 0, null, 0, null);

        // 7. 2 đã hủy (1 hoàn cọc, 1 không hoàn)
        createSeedBooking(bookingRepository, bookingNightRepository, bookingEventRepository, paymentRepository,
            surchargeRepository, reviewRepository, pricingService,
            "BK-DEMO-010", guest1, guest1.getFullName(), guest1.getPhone(), guest1.getEmail(),
            rooms.get("204"), today.plusDays(10), today.plusDays(12), 2, BookingStatus.CANCELLED,
            BookingSource.GUEST_ONLINE, now.minusDays(2), staff1, null, null, 0, "EARLY_REFUND", 0, null);

        createSeedBooking(bookingRepository, bookingNightRepository, bookingEventRepository, paymentRepository,
            surchargeRepository, reviewRepository, pricingService,
            "BK-DEMO-011", guest2, guest2.getFullName(), guest2.getPhone(), guest2.getEmail(),
            rooms.get("205"), today.plusDays(1), today.plusDays(3), 2, BookingStatus.CANCELLED,
            BookingSource.GUEST_ONLINE, now.minusDays(2), staff1, null, null, 0, "LATE_NO_REFUND", 0, null);

        // 8. 1 không đến (NO_SHOW)
        createSeedBooking(bookingRepository, bookingNightRepository, bookingEventRepository, paymentRepository,
            surchargeRepository, reviewRepository, pricingService,
            "BK-DEMO-012", null, "Phạm Quốc Bảo", "0903000012", "bao.pham@example.com",
            rooms.get("302"), today.minusDays(2), today, 4, BookingStatus.NO_SHOW,
            BookingSource.STAFF_ASSISTED, now.minusDays(5), staff1, null, null, 0, null, 0, null);

        // 9. 2 đã trả phòng (1 có đánh giá 5 sao)
        createSeedBooking(bookingRepository, bookingNightRepository, bookingEventRepository, paymentRepository,
            surchargeRepository, reviewRepository, pricingService,
            "BK-DEMO-013", guest1, guest1.getFullName(), guest1.getPhone(), guest1.getEmail(),
            rooms.get("106"), today.minusDays(6), today.minusDays(4), 2, BookingStatus.CHECKED_OUT,
            BookingSource.GUEST_ONLINE, now.minusDays(8), staff1, null, null, 0, null,
            5, "Phòng sạch sẽ, lễ tân nhiệt tình, vị trí thuận tiện.");

        createSeedBooking(bookingRepository, bookingNightRepository, bookingEventRepository, paymentRepository,
            surchargeRepository, reviewRepository, pricingService,
            "BK-DEMO-014", guest2, guest2.getFullName(), guest2.getPhone(), guest2.getEmail(),
            rooms.get("206"), today.minusDays(5), today.minusDays(3), 2, BookingStatus.CHECKED_OUT,
            BookingSource.GUEST_ONLINE, now.minusDays(7), staff1, null, "Giặt ủi", 120_000L, null, 0, null);

        // 10. 1 đặt phòng Suite tương lai để demo chống trùng trên phòng 402 còn lại
        createSeedBooking(bookingRepository, bookingNightRepository, bookingEventRepository, paymentRepository,
            surchargeRepository, reviewRepository, pricingService,
            "BK-DEMO-015", guest1, guest1.getFullName(), guest1.getPhone(), guest1.getEmail(),
            rooms.get("401"), today.plusDays(1), today.plusDays(4), 3, BookingStatus.CONFIRMED,
            BookingSource.GUEST_ONLINE, now.minusDays(1), staff1, null, null, 0, null, 0, null);
    }

    private void createSeedBooking(
            BookingRepository bookingRepository,
            BookingNightRepository bookingNightRepository,
            BookingEventRepository bookingEventRepository,
            PaymentRepository paymentRepository,
            SurchargeRepository surchargeRepository,
            ReviewRepository reviewRepository,
            PricingService pricingService,
            String code,
            User user,
            String guestName,
            String guestPhone,
            String guestEmail,
            Room room,
            LocalDate checkIn,
            LocalDate checkOut,
            int guestCount,
            BookingStatus status,
            BookingSource source,
            LocalDateTime createdAt,
            User staff,
            LocalDateTime holdExpiresAt,
            String surchargeName,
            long surchargeAmount,
            String cancelMode,
            int reviewStars,
            String reviewComment) {
        if (bookingRepository.existsByCode(code)) {
            return;
        }
        PricingResult pricing = pricingService.calculate(room.getRoomType(), checkIn, checkOut);
        Booking booking = new Booking(
            code, guestName, guestPhone, room.getRoomType(), room,
            checkIn, checkOut, pricing.totalAmount(), pricing.depositAmount(),
            BookingStatus.PENDING_DEPOSIT, source, createdAt
        );
        booking.setUser(user);
        booking.setGuestEmail(guestEmail);
        booking.setGuestCount(guestCount);
        booking.setCreatedBy(source == BookingSource.STAFF_ASSISTED ? staff : user);
        booking.setHoldExpiresAt(holdExpiresAt != null ? holdExpiresAt : createdAt.plusMinutes(30));

        switch (status) {
            case PENDING_DEPOSIT -> booking.changeStatus(BookingStatus.PENDING_DEPOSIT);
            case AWAITING_CONFIRMATION -> booking.changeStatus(BookingStatus.AWAITING_CONFIRMATION);
            case EXPIRED -> booking.changeStatus(BookingStatus.EXPIRED);
            case CONFIRMED -> booking.changeStatus(BookingStatus.CONFIRMED);
            case CHECKED_IN -> booking.checkIn("CCCD 1234", checkIn.atTime(14, 0));
            case CHECKED_OUT -> {
                booking.checkIn("CCCD 5678", checkIn.atTime(14, 0));
                booking.checkOut(checkOut.atTime(11, 30));
            }
            case NO_SHOW -> booking.markNoShow(checkIn.plusDays(1).atTime(0, 30));
            case CANCELLED -> {
                if ("EARLY_REFUND".equals(cancelMode)) {
                    booking.cancel(CancelCause.GUEST_REQUEST, "Đổi kế hoạch chuyến đi (hủy sớm)",
                        createdAt.plusHours(4), pricing.depositAmount(), false);
                } else {
                    booking.cancel(CancelCause.GUEST_REQUEST, "Bận việc đột xuất (hủy sát giờ)",
                        createdAt.plusHours(2), 0L, false);
                }
            }
        }

        booking = bookingRepository.save(booking);

        for (NightPrice night : pricing.nights()) {
            bookingNightRepository.save(new BookingNight(booking, night.date(), night.nightPrice()));
        }

        String creator = source == BookingSource.STAFF_ASSISTED ? staff.getFullName() : guestName;
        bookingEventRepository.save(new BookingEvent(
            booking, null, BookingStatus.PENDING_DEPOSIT, creator, "Tạo đặt phòng mẫu", createdAt));
        if (status != BookingStatus.PENDING_DEPOSIT) {
            String actor = (status == BookingStatus.AWAITING_CONFIRMATION) ? guestName
                : (status == BookingStatus.EXPIRED) ? "SYSTEM" : staff.getFullName();
            LocalDateTime eventAt = status == BookingStatus.EXPIRED
                ? booking.getHoldExpiresAt() : createdAt.plusMinutes(20);
            bookingEventRepository.save(new BookingEvent(
                booking, BookingStatus.PENDING_DEPOSIT, status, actor, "Dữ liệu mẫu dev", eventAt));
        }

        PaymentMethod depositMethod = source == BookingSource.STAFF_ASSISTED
            ? PaymentMethod.CASH : PaymentMethod.BANK_TRANSFER;
        if (status == BookingStatus.CONFIRMED || status == BookingStatus.CHECKED_IN
                || status == BookingStatus.CHECKED_OUT || status == BookingStatus.NO_SHOW
                || status == BookingStatus.CANCELLED) {
            paymentRepository.save(new Payment(
                booking, PaymentType.DEPOSIT, pricing.depositAmount(), depositMethod,
                "Thu cọc mẫu " + code, staff, createdAt.plusMinutes(30)));
        }
        if ("EARLY_REFUND".equals(cancelMode)) {
            paymentRepository.save(new Payment(
                booking, PaymentType.REFUND, pricing.depositAmount(), PaymentMethod.BANK_TRANSFER,
                "Hoàn cọc hủy sớm mẫu", staff, createdAt.plusHours(5)));
        }
        if (surchargeName != null && surchargeAmount > 0) {
            surchargeRepository.save(new Surcharge(
                booking, surchargeName, surchargeAmount, staff, checkIn.atTime(18, 0)));
        }
        if (status == BookingStatus.CHECKED_OUT) {
            long extra = pricing.totalAmount() + surchargeAmount - pricing.depositAmount();
            paymentRepository.save(new Payment(
                booking, PaymentType.EXTRA_PAYMENT, extra, PaymentMethod.CASH,
                "Thanh toán khi trả phòng mẫu", staff, checkOut.atTime(11, 20)));
        }
        if (reviewStars > 0 && user != null && status == BookingStatus.CHECKED_OUT) {
            reviewRepository.save(new Review(
                booking, user, room.getRoomType(), reviewStars, reviewComment, checkOut.atTime(15, 0)));
        }
    }
}
