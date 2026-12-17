package com.wasim.hotel.services;

import com.wasim.hotel.entities.BookingStatus;
import com.wasim.hotel.entities.BookingPaymentStatus;
import com.wasim.hotel.entities.HotelRoom;
import com.wasim.hotel.entities.HotelBooking;
import com.wasim.hotel.entities.RoomUnitStatus;
import com.wasim.hotel.entities.RoomType;
import com.wasim.hotel.events.BookingStatusChangedEvent;
import com.wasim.hotel.exceptions.BookingConflictException;
import com.wasim.hotel.payload.BookingRequest;
import com.wasim.hotel.repositories.HotelBookingRepository;
import com.wasim.hotel.repositories.HotelRepository;
import com.wasim.hotel.repositories.HotelRoomRepository;
import com.wasim.hotel.repositories.RoomTypeRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RoomBookingServiceTest {

    @Mock
    private RoomTypeRepository roomTypeRepository;

    @Mock
    private HotelBookingRepository bookingRepository;

    @Mock
    private HotelRepository hotelRepository;

    @Mock
    private HotelRoomRepository hotelRoomRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private RoomBookingService service;

    @Test
    void createsPendingBookingForAuthenticatedAccountWhenInventoryIsAvailable() {
        RoomType roomType = new RoomType(
                "room-type-1", "hotel-1", "Queen", "A quiet room", 2, 3, new BigDecimal("125.00"));
        LocalDate checkIn = LocalDate.now().plusDays(10);
        BookingRequest request = new BookingRequest("room-type-1", checkIn, checkIn.plusDays(2), 2, 1);
        when(roomTypeRepository.findByIdForUpdate("room-type-1")).thenReturn(Optional.of(roomType));
        when(bookingRepository.countReservedRooms(
                "room-type-1", checkIn, checkIn.plusDays(2),
                List.of(BookingStatus.PENDING, BookingStatus.CONFIRMED, BookingStatus.CHECKED_IN)))
                .thenReturn(1L);
        when(hotelRoomRepository.findByRoomTypeIdAndStatusOrderByRoomNumberDesc(
                "room-type-1", RoomUnitStatus.AVAILABLE))
                .thenReturn(List.of(room("room-1", "R001", RoomUnitStatus.AVAILABLE),
                        room("room-2", "R002", RoomUnitStatus.AVAILABLE),
                        room("room-3", "R003", RoomUnitStatus.AVAILABLE)));

        service.createBooking("account-1", request);

        ArgumentCaptor<HotelBooking> booking = ArgumentCaptor.forClass(HotelBooking.class);
        verify(bookingRepository).save(booking.capture());
        assertEquals("account-1", booking.getValue().getUserId());
        assertEquals(BookingStatus.PENDING, booking.getValue().getStatus());
        assertEquals(new BigDecimal("125.00"), booking.getValue().getPricePerNight());
    }

    @Test
    void marksRoomAvailableAfterCleaning() {
        HotelRoom room = room("room-1", "R001", RoomUnitStatus.CLEANING);
        when(hotelRoomRepository.findById("room-1")).thenReturn(Optional.of(room));
        when(roomTypeRepository.findByIdForUpdate("room-type-1")).thenReturn(Optional.of(roomType()));
        when(hotelRoomRepository.findByIdForUpdate("room-1")).thenReturn(Optional.of(room));

        service.changeRoomUnitStatus("room-1", RoomUnitStatus.AVAILABLE);

        assertEquals(RoomUnitStatus.AVAILABLE, room.getStatus());
        verify(hotelRoomRepository).save(room);
    }

    @Test
    void preventsTakingOccupiedRoomOutOfService() {
        HotelRoom room = room("room-1", "R001", RoomUnitStatus.OCCUPIED);
        when(hotelRoomRepository.findById("room-1")).thenReturn(Optional.of(room));
        when(roomTypeRepository.findByIdForUpdate("room-type-1")).thenReturn(Optional.of(roomType()));
        when(hotelRoomRepository.findByIdForUpdate("room-1")).thenReturn(Optional.of(room));

        assertThrows(BookingConflictException.class,
                () -> service.changeRoomUnitStatus("room-1", RoomUnitStatus.MAINTENANCE));

        verify(hotelRoomRepository, never()).save(any());
    }

    @Test
    void preventsMaintenanceForRoomAssignedToUpcomingBooking() {
        LocalDate checkIn = LocalDate.now().plusDays(3);
        HotelBooking booking = booking("booking-1", checkIn, checkIn.plusDays(2),
                BookingStatus.CONFIRMED, 1);
        booking.setAssignedRoomNumbers(List.of("R001"));
        HotelRoom room = room("room-1", "R001", RoomUnitStatus.AVAILABLE);
        when(hotelRoomRepository.findById("room-1")).thenReturn(Optional.of(room));
        when(roomTypeRepository.findByIdForUpdate("room-type-1")).thenReturn(Optional.of(roomType()));
        when(hotelRoomRepository.findByIdForUpdate("room-1")).thenReturn(Optional.of(room));
        when(bookingRepository.findByRoomTypeIdAndStatusIn(
                "room-type-1", List.of(BookingStatus.CONFIRMED, BookingStatus.CHECKED_IN)))
                .thenReturn(List.of(booking));

        assertThrows(BookingConflictException.class,
                () -> service.changeRoomUnitStatus("room-1", RoomUnitStatus.MAINTENANCE));

        verify(hotelRoomRepository, never()).save(any());
    }

    @Test
    void checkoutMovesRoomToCleaningBeforeItCanBeUsedAgain() {
        LocalDate today = LocalDate.now();
        HotelBooking booking = booking("booking-1", today.minusDays(1), today,
                BookingStatus.CHECKED_IN, 1);
        booking.setAssignedRoomNumbers(List.of("R001"));
        HotelRoom room = room("room-1", "R001", RoomUnitStatus.OCCUPIED);
        when(bookingRepository.findByIdForUpdate("booking-1")).thenReturn(Optional.of(booking));
        when(roomTypeRepository.findByIdForUpdate("room-type-1")).thenReturn(Optional.of(roomType()));
        when(hotelRoomRepository.findByRoomTypeIdOrderByRoomNumberAsc("room-type-1"))
                .thenReturn(List.of(room));
        when(bookingRepository.save(booking)).thenReturn(booking);

        service.checkOut("booking-1");

        assertEquals(RoomUnitStatus.CLEANING, room.getStatus());
    }


    @Test
    void rejectsBookingWhenRoomTypeHasNoInventoryForDates() {
        RoomType roomType = new RoomType(
                "room-type-1", "hotel-1", "Queen", null, 2, 2, new BigDecimal("125.00"));
        LocalDate checkIn = LocalDate.now().plusDays(10);
        BookingRequest request = new BookingRequest("room-type-1", checkIn, checkIn.plusDays(2), 2, 1);
        when(roomTypeRepository.findByIdForUpdate("room-type-1")).thenReturn(Optional.of(roomType));
        when(bookingRepository.countReservedRooms(
                "room-type-1", checkIn, checkIn.plusDays(2),
                List.of(BookingStatus.PENDING, BookingStatus.CONFIRMED, BookingStatus.CHECKED_IN)))
                .thenReturn(2L);

        assertThrows(BookingConflictException.class, () -> service.createBooking("account-1", request));

        verify(bookingRepository, never()).save(any());
    }

    @Test
    void maintenanceRoomsAreExcludedFromNewBookingAvailability() {
        RoomType roomType = roomType();
        LocalDate checkIn = LocalDate.now().plusDays(10);
        BookingRequest request = new BookingRequest("room-type-1", checkIn, checkIn.plusDays(2), 2, 3);
        when(roomTypeRepository.findByIdForUpdate("room-type-1")).thenReturn(Optional.of(roomType));
        when(bookingRepository.countReservedRooms(
                "room-type-1", checkIn, checkIn.plusDays(2),
                List.of(BookingStatus.PENDING, BookingStatus.CONFIRMED, BookingStatus.CHECKED_IN)))
                .thenReturn(0L);
        when(hotelRoomRepository.findByRoomTypeIdAndStatusOrderByRoomNumberDesc(
                "room-type-1", RoomUnitStatus.AVAILABLE))
                .thenReturn(List.of(room("room-1", "R001", RoomUnitStatus.AVAILABLE),
                        room("room-2", "R002", RoomUnitStatus.AVAILABLE)));

        assertThrows(BookingConflictException.class, () -> service.createBooking("account-1", request));

        verify(bookingRepository, never()).save(any());
    }

    @Test
    void confirmingBookingAssignsEnoughDistinctPhysicalRooms() {
        LocalDate checkIn = LocalDate.now().plusDays(4);
        HotelBooking booking = booking("booking-1", checkIn, checkIn.plusDays(2), BookingStatus.PENDING, 2);
        when(bookingRepository.findByIdForUpdate("booking-1")).thenReturn(Optional.of(booking));
        when(roomTypeRepository.findByIdForUpdate("room-type-1")).thenReturn(Optional.of(roomType()));
        when(bookingRepository.findOverlappingBookings(
                "room-type-1", List.of(BookingStatus.CONFIRMED, BookingStatus.CHECKED_IN),
                checkIn.plusDays(2), checkIn)).thenReturn(List.of());
        when(hotelRoomRepository.findByRoomTypeIdOrderByRoomNumberAsc("room-type-1"))
                .thenReturn(List.of(
                        room("room-1", "R001", RoomUnitStatus.AVAILABLE),
                        room("room-2", "R002", RoomUnitStatus.AVAILABLE),
                        room("room-3", "R003", RoomUnitStatus.AVAILABLE)));

        service.changeStatus("booking-1", BookingStatus.CONFIRMED);

        assertEquals(List.of("R001", "R002"), booking.getAssignedRoomNumbers());
        assertEquals(BookingStatus.CONFIRMED, booking.getStatus());
        verify(bookingRepository).save(booking);
        ArgumentCaptor<BookingStatusChangedEvent> event =
                ArgumentCaptor.forClass(BookingStatusChangedEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertEquals(BookingStatus.CONFIRMED, event.getValue().status());
    }

    @Test
    void confirmingBookingFailsWhenPhysicalRoomCapacityIsInsufficient() {
        LocalDate checkIn = LocalDate.now().plusDays(4);
        HotelBooking booking = booking("booking-1", checkIn, checkIn.plusDays(2), BookingStatus.PENDING, 2);
        when(bookingRepository.findByIdForUpdate("booking-1")).thenReturn(Optional.of(booking));
        when(roomTypeRepository.findByIdForUpdate("room-type-1")).thenReturn(Optional.of(roomType()));
        when(bookingRepository.findOverlappingBookings(
                "room-type-1", List.of(BookingStatus.CONFIRMED, BookingStatus.CHECKED_IN),
                checkIn.plusDays(2), checkIn)).thenReturn(List.of());
        when(hotelRoomRepository.findByRoomTypeIdOrderByRoomNumberAsc("room-type-1"))
                .thenReturn(List.of(room("room-1", "R001", RoomUnitStatus.AVAILABLE)));

        assertThrows(BookingConflictException.class,
                () -> service.changeStatus("booking-1", BookingStatus.CONFIRMED));

        verify(bookingRepository, never()).save(any());
    }

    @Test
    void assignsRoomsToExistingConfirmedBookingWithoutCountingItAgainstItself() {
        LocalDate checkIn = LocalDate.now().plusDays(2);
        HotelBooking booking = booking("booking-1", checkIn, checkIn.plusDays(2), BookingStatus.CONFIRMED, 1);
        when(bookingRepository.findByIdForUpdate("booking-1")).thenReturn(Optional.of(booking));
        when(roomTypeRepository.findByIdForUpdate("room-type-1")).thenReturn(Optional.of(roomType()));
        when(bookingRepository.findOverlappingBookings(
                "room-type-1", List.of(BookingStatus.CONFIRMED, BookingStatus.CHECKED_IN),
                checkIn.plusDays(2), checkIn)).thenReturn(List.of(booking));
        when(hotelRoomRepository.findByRoomTypeIdOrderByRoomNumberAsc("room-type-1"))
                .thenReturn(List.of(room("room-1", "R001", RoomUnitStatus.AVAILABLE)));

        service.assignRooms("booking-1");

        assertEquals(List.of("R001"), booking.getAssignedRoomNumbers());
        verify(bookingRepository).save(booking);
    }

    @Test
    void checkingInMarksAssignedRoomsOccupied() {
        HotelBooking booking = booking("booking-1", LocalDate.now(), LocalDate.now().plusDays(1),
                BookingStatus.CONFIRMED, 1);
        booking.setAssignedRoomNumbers(List.of("R001"));
        HotelRoom room = room("room-1", "R001", RoomUnitStatus.AVAILABLE);
        when(bookingRepository.findByIdForUpdate("booking-1")).thenReturn(Optional.of(booking));
        when(roomTypeRepository.findByIdForUpdate("room-type-1")).thenReturn(Optional.of(roomType()));
        when(hotelRoomRepository.findByRoomTypeIdOrderByRoomNumberAsc("room-type-1"))
                .thenReturn(List.of(room));

        service.checkIn("booking-1");

        assertEquals(RoomUnitStatus.OCCUPIED, room.getStatus());
        assertEquals(BookingStatus.CHECKED_IN, booking.getStatus());
        assertNotNull(booking.getCheckedInAt());
        verify(bookingRepository).save(booking);
        ArgumentCaptor<BookingStatusChangedEvent> event =
                ArgumentCaptor.forClass(BookingStatusChangedEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertEquals(BookingStatus.CHECKED_IN, event.getValue().status());
    }

    @Test
    void checkingOutReleasesAssignedRooms() {
        LocalDate today = LocalDate.now();
        HotelBooking booking = booking("booking-1", today.minusDays(1), today,
                BookingStatus.CHECKED_IN, 1);
        booking.setAssignedRoomNumbers(List.of("R001"));
        HotelRoom room = room("room-1", "R001", RoomUnitStatus.OCCUPIED);
        when(bookingRepository.findByIdForUpdate("booking-1")).thenReturn(Optional.of(booking));
        when(roomTypeRepository.findByIdForUpdate("room-type-1")).thenReturn(Optional.of(roomType()));
        when(hotelRoomRepository.findByRoomTypeIdOrderByRoomNumberAsc("room-type-1"))
                .thenReturn(List.of(room));

        service.checkOut("booking-1");

        assertEquals(RoomUnitStatus.CLEANING, room.getStatus());
        assertEquals(BookingStatus.CHECKED_OUT, booking.getStatus());
        assertNotNull(booking.getCheckedOutAt());
        verify(bookingRepository).save(booking);
    }

    @Test
    void rejectsInvalidDateRange() {
        LocalDate checkIn = LocalDate.now().plusDays(5);
        BookingRequest request = new BookingRequest("room-type-1", checkIn, checkIn, 1, 1);

        assertThrows(com.wasim.hotel.exceptions.InvalidBookingException.class,
                () -> service.createBooking("account-1", request));

        verify(roomTypeRepository, never()).findByIdForUpdate(any());
        verify(bookingRepository, never()).save(any());
    }

    @Test
    void adjacentStayDoesNotOverlap() {
        RoomType roomType = new RoomType(
                "room-type-1", "hotel-1", "Queen", null, 2, 1, new BigDecimal("125.00"));
        LocalDate checkIn = LocalDate.now().plusDays(10);
        BookingRequest request = new BookingRequest("room-type-1", checkIn, checkIn.plusDays(2), 1, 1);
        when(roomTypeRepository.findByIdForUpdate("room-type-1")).thenReturn(Optional.of(roomType));
        when(bookingRepository.countReservedRooms(
                "room-type-1", checkIn, checkIn.plusDays(2),
                List.of(BookingStatus.PENDING, BookingStatus.CONFIRMED, BookingStatus.CHECKED_IN)))
                .thenReturn(0L);
        when(hotelRoomRepository.findByRoomTypeIdAndStatusOrderByRoomNumberDesc(
                "room-type-1", RoomUnitStatus.AVAILABLE))
                .thenReturn(List.of(room("room-1", "R001", RoomUnitStatus.AVAILABLE)));
        when(bookingRepository.save(any(HotelBooking.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        HotelBooking booking = service.createBooking("account-1", request);

        assertNotNull(booking);
        assertEquals(BookingStatus.PENDING, booking.getStatus());
    }

    @Test
    void storesGuestEmailForBookingNotifications() {
        RoomType roomType = roomType();
        LocalDate checkIn = LocalDate.now().plusDays(10);
        BookingRequest request = new BookingRequest("room-type-1", checkIn, checkIn.plusDays(2), 1, 1);
        when(roomTypeRepository.findByIdForUpdate("room-type-1")).thenReturn(Optional.of(roomType));
        when(bookingRepository.countReservedRooms(
                "room-type-1", checkIn, checkIn.plusDays(2),
                List.of(BookingStatus.PENDING, BookingStatus.CONFIRMED, BookingStatus.CHECKED_IN)))
                .thenReturn(0L);
        when(hotelRoomRepository.findByRoomTypeIdAndStatusOrderByRoomNumberDesc(
                "room-type-1", RoomUnitStatus.AVAILABLE))
                .thenReturn(List.of(room("room-1", "R001", RoomUnitStatus.AVAILABLE)));
        when(bookingRepository.save(any(HotelBooking.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        HotelBooking booking = service.createBooking("account-1", "traveller@example.com", request);

        assertEquals("traveller@example.com", booking.getGuestEmail());
    }

    @Test
    void successfulRazorpayPaymentConfirmsAndAssignsBooking() {
        ReflectionTestUtils.setField(service, "razorpayPaymentsEnabled", true);
        LocalDate checkIn = LocalDate.now().plusDays(5);
        HotelBooking booking = booking("booking-1", checkIn, checkIn.plusDays(2), BookingStatus.PENDING, 1);
        booking.setPaymentStatus(BookingPaymentStatus.CHECKOUT_PENDING);
        booking.setRazorpayOrderId("order_test_1");
        when(bookingRepository.findByIdForUpdate("booking-1")).thenReturn(Optional.of(booking));
        when(roomTypeRepository.findByIdForUpdate("room-type-1")).thenReturn(Optional.of(roomType()));
        when(bookingRepository.findOverlappingBookings(
                "room-type-1", List.of(BookingStatus.CONFIRMED, BookingStatus.CHECKED_IN),
                checkIn.plusDays(2), checkIn)).thenReturn(List.of());
        when(hotelRoomRepository.findByRoomTypeIdOrderByRoomNumberAsc("room-type-1"))
                .thenReturn(List.of(room("room-1", "R001", RoomUnitStatus.AVAILABLE)));
        when(bookingRepository.save(booking)).thenReturn(booking);

        service.completeRazorpayPayment("booking-1", "order_test_1", "pay_test_1", 25000, "INR");

        assertEquals(BookingPaymentStatus.PAID, booking.getPaymentStatus());
        assertEquals(BookingStatus.CONFIRMED, booking.getStatus());
        assertEquals(List.of("R001"), booking.getAssignedRoomNumbers());
        assertEquals("pay_test_1", booking.getRazorpayPaymentId());
    }

    @Test
    void rejectsRazorpayPaymentAmountThatDoesNotMatchTheBooking() {
        ReflectionTestUtils.setField(service, "razorpayPaymentsEnabled", true);
        LocalDate checkIn = LocalDate.now().plusDays(5);
        HotelBooking booking = booking("booking-1", checkIn, checkIn.plusDays(2), BookingStatus.PENDING, 1);
        booking.setPaymentStatus(BookingPaymentStatus.CHECKOUT_PENDING);
        booking.setRazorpayOrderId("order_test_1");
        when(bookingRepository.findByIdForUpdate("booking-1")).thenReturn(Optional.of(booking));

        assertThrows(BookingConflictException.class,
                () -> service.completeRazorpayPayment("booking-1", "order_test_1", "pay_test_1", 1, "INR"));

        verify(bookingRepository, never()).save(any());
    }

    @Test
    void expiresOverdueUnpaidBookingAndReleasesReservedRooms() {
        ReflectionTestUtils.setField(service, "razorpayPaymentsEnabled", true);
        ReflectionTestUtils.setField(service, "pendingBookingExpirySeconds", 900L);
        Instant now = Instant.now();
        LocalDate checkIn = LocalDate.now().plusDays(5);
        HotelBooking booking = new HotelBooking(
                "booking-1", "room-type-1", "hotel-1", "account-1",
                checkIn, checkIn.plusDays(2), 1, 1, new BigDecimal("125.00"),
                BookingStatus.PENDING, now.minusSeconds(901));
        booking.setPaymentStatus(BookingPaymentStatus.CHECKOUT_PENDING);
        booking.setRazorpayOrderId("order_test_1");
        booking.setAssignedRoomNumbers(List.of("R001"));
        when(bookingRepository.findByIdForUpdate("booking-1")).thenReturn(Optional.of(booking));
        when(roomTypeRepository.findByIdForUpdate("room-type-1")).thenReturn(Optional.of(roomType()));

        boolean expired = service.expirePendingBookingIfOverdue("booking-1", now);

        assertTrue(expired);
        assertEquals(BookingStatus.CANCELLED, booking.getStatus());
        assertEquals(BookingPaymentStatus.FAILED, booking.getPaymentStatus());
        assertEquals(List.of(), booking.getAssignedRoomNumbers());
        assertEquals("order_test_1", booking.getRazorpayOrderId());
        verify(bookingRepository).save(booking);
        ArgumentCaptor<BookingStatusChangedEvent> event =
                ArgumentCaptor.forClass(BookingStatusChangedEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertEquals(BookingStatus.CANCELLED, event.getValue().status());
    }

    @Test
    void doesNotExpireBookingBeforeConfiguredPaymentWindow() {
        ReflectionTestUtils.setField(service, "razorpayPaymentsEnabled", true);
        ReflectionTestUtils.setField(service, "pendingBookingExpirySeconds", 900L);
        Instant now = Instant.now();
        LocalDate checkIn = LocalDate.now().plusDays(5);
        HotelBooking booking = new HotelBooking(
                "booking-1", "room-type-1", "hotel-1", "account-1",
                checkIn, checkIn.plusDays(2), 1, 1, new BigDecimal("125.00"),
                BookingStatus.PENDING, now.minusSeconds(899));
        when(bookingRepository.findByIdForUpdate("booking-1")).thenReturn(Optional.of(booking));

        boolean expired = service.expirePendingBookingIfOverdue("booking-1", now);

        assertFalse(expired);
        assertEquals(BookingStatus.PENDING, booking.getStatus());
        verify(bookingRepository, never()).save(any());
    }

    @Test
    void guestCannotTriggerExpiryOfAnotherUsersBookingDuringCheckout() {
        ReflectionTestUtils.setField(service, "razorpayPaymentsEnabled", true);
        ReflectionTestUtils.setField(service, "pendingBookingExpirySeconds", 900L);
        Instant now = Instant.now();
        LocalDate checkIn = LocalDate.now().plusDays(5);
        HotelBooking booking = new HotelBooking(
                "booking-1", "room-type-1", "hotel-1", "owner-1",
                checkIn, checkIn.plusDays(2), 1, 1, new BigDecimal("125.00"),
                BookingStatus.PENDING, now.minusSeconds(901));
        when(bookingRepository.findByIdForUpdate("booking-1")).thenReturn(Optional.of(booking));

        assertThrows(AccessDeniedException.class,
                () -> service.expirePendingBookingIfOverdue("booking-1", "other-user", now));

        assertEquals(BookingStatus.PENDING, booking.getStatus());
        verify(bookingRepository, never()).save(any());
    }

    @Test
    void doesNotExpirePendingBookingsWhenOnlinePaymentsAreDisabled() {
        ReflectionTestUtils.setField(service, "razorpayPaymentsEnabled", false);

        boolean expired = service.expirePendingBookingIfOverdue("booking-1", Instant.now());

        assertFalse(expired);
        verify(bookingRepository, never()).findByIdForUpdate(any());
    }

    @Test
    void lateRazorpayPaymentForCancelledBookingRequiresAutomaticRefund() {
        LocalDate checkIn = LocalDate.now().plusDays(5);
        HotelBooking booking = booking("booking-1", checkIn, checkIn.plusDays(2), BookingStatus.CANCELLED, 1);
        booking.setPaymentStatus(BookingPaymentStatus.FAILED);
        booking.setRazorpayOrderId("order_test_1");
        when(bookingRepository.findByIdForUpdate("booking-1")).thenReturn(Optional.of(booking));
        when(bookingRepository.save(booking)).thenReturn(booking);

        boolean refundRequired = service.completeRazorpayPayment(
                "booking-1", "order_test_1", "pay_test_1", 25000, "INR");

        assertTrue(refundRequired);
        assertEquals(BookingPaymentStatus.REFUND_PENDING, booking.getPaymentStatus());
        assertEquals("pay_test_1", booking.getRazorpayPaymentId());
    }

    @Test
    void preventsAdminConfirmationBeforeRazorpayPaymentWhenPaymentsAreEnabled() {
        ReflectionTestUtils.setField(service, "razorpayPaymentsEnabled", true);
        HotelBooking booking = booking("booking-1", LocalDate.now().plusDays(5),
                LocalDate.now().plusDays(7), BookingStatus.PENDING, 1);
        when(bookingRepository.findByIdForUpdate("booking-1")).thenReturn(Optional.of(booking));
        when(roomTypeRepository.findByIdForUpdate("room-type-1")).thenReturn(Optional.of(roomType()));

        assertThrows(BookingConflictException.class,
                () -> service.changeStatus("booking-1", BookingStatus.CONFIRMED));

        verify(bookingRepository, never()).save(any());
    }

    @Test
    void guestCancellationPublishesStatusNotification() {
        LocalDate checkIn = LocalDate.now().plusDays(5);
        HotelBooking booking = booking("booking-1", checkIn, checkIn.plusDays(2),
                BookingStatus.CONFIRMED, 1);
        booking.setGuestEmail("traveller@example.com");
        when(bookingRepository.findByIdForUpdate("booking-1")).thenReturn(Optional.of(booking));
        when(bookingRepository.save(booking)).thenReturn(booking);

        service.cancelMyBooking("account-1", "booking-1");

        ArgumentCaptor<BookingStatusChangedEvent> event =
                ArgumentCaptor.forClass(BookingStatusChangedEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertEquals("traveller@example.com", event.getValue().guestEmail());
        assertEquals(BookingStatus.CANCELLED, event.getValue().status());
    }

    @Test
    void cancellingConfirmedBookingClearsAssignedRooms() {
        LocalDate checkIn = LocalDate.now().plusDays(5);
        HotelBooking booking = booking("booking-1", checkIn, checkIn.plusDays(2),
                BookingStatus.CONFIRMED, 1);
        booking.setAssignedRoomNumbers(List.of("R001"));
        when(bookingRepository.findByIdForUpdate("booking-1")).thenReturn(Optional.of(booking));

        service.cancelMyBooking("account-1", "booking-1");

        assertEquals(BookingStatus.CANCELLED, booking.getStatus());
        assertEquals(List.of(), booking.getAssignedRoomNumbers());
        ArgumentCaptor<BookingStatusChangedEvent> event =
                ArgumentCaptor.forClass(BookingStatusChangedEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertEquals(BookingStatus.CANCELLED, event.getValue().status());
    }

    private static RoomType roomType() {
        return new RoomType("room-type-1", "hotel-1", "Queen", null, 2, 3, new BigDecimal("125.00"));
    }

    private static HotelRoom room(String id, String number, RoomUnitStatus status) {
        return new HotelRoom(id, "room-type-1", number, status);
    }

    private static HotelBooking booking(
            String id, LocalDate checkIn, LocalDate checkOut, BookingStatus status, int rooms) {
        return new HotelBooking(id, "room-type-1", "hotel-1", "account-1", checkIn, checkOut,
                rooms, rooms, new BigDecimal("125.00"), status, java.time.Instant.now());
    }
}