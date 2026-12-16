package com.wasim.hotel.services;

import com.wasim.hotel.entities.BookingStatus;
import com.wasim.hotel.entities.HotelRoom;
import com.wasim.hotel.entities.HotelBooking;
import com.wasim.hotel.entities.RoomUnitStatus;
import com.wasim.hotel.entities.RoomType;
import com.wasim.hotel.exceptions.BookingConflictException;
import com.wasim.hotel.exceptions.InvalidBookingException;
import com.wasim.hotel.exceptions.ResourceNotFoundException;
import com.wasim.hotel.events.BookingStatusChangedEvent;
import com.wasim.hotel.payload.AvailabilityResponse;
import com.wasim.hotel.payload.BookingRequest;
import com.wasim.hotel.payload.OccupancyDashboardResponse;
import com.wasim.hotel.payload.RoomOccupancyResponse;
import com.wasim.hotel.payload.RoomTypeRequest;
import com.wasim.hotel.repositories.HotelBookingRepository;
import com.wasim.hotel.repositories.HotelRepository;
import com.wasim.hotel.repositories.HotelRoomRepository;
import com.wasim.hotel.repositories.RoomTypeRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class RoomBookingService {

    private static final List<BookingStatus> RESERVING_STATUSES =
            List.of(BookingStatus.PENDING, BookingStatus.CONFIRMED, BookingStatus.CHECKED_IN);
    private static final List<BookingStatus> ASSIGNED_STATUSES =
            List.of(BookingStatus.CONFIRMED, BookingStatus.CHECKED_IN);

    private final RoomTypeRepository roomTypeRepository;
    private final HotelBookingRepository bookingRepository;
    private final HotelRepository hotelRepository;
    private final HotelRoomRepository hotelRoomRepository;
    private final ApplicationEventPublisher eventPublisher;

    public RoomBookingService(RoomTypeRepository roomTypeRepository,
                              HotelBookingRepository bookingRepository,
                              HotelRepository hotelRepository,
                              HotelRoomRepository hotelRoomRepository,
                              ApplicationEventPublisher eventPublisher) {
        this.roomTypeRepository = roomTypeRepository;
        this.bookingRepository = bookingRepository;
        this.hotelRepository = hotelRepository;
        this.hotelRoomRepository = hotelRoomRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public RoomType addRoomType(String hotelId, RoomTypeRequest request) {
        if (!hotelRepository.existsById(hotelId)) {
            throw new ResourceNotFoundException("Hotel with id " + hotelId + " does not exist");
        }
        RoomType roomType = roomTypeRepository.save(new RoomType(
                UUID.randomUUID().toString(), hotelId, request.name().trim(),
                request.description(), request.maxGuests(), request.totalRooms(),
                request.pricePerNight()));
        resizePhysicalInventory(roomType, 0, request.totalRooms());
        return roomType;
    }

    @Transactional(readOnly = true)
    public List<RoomType> getRoomTypes(String hotelId) {
        if (!hotelRepository.existsById(hotelId)) {
            throw new ResourceNotFoundException("Hotel with id " + hotelId + " does not exist");
        }
        return roomTypeRepository.findByHotelIdOrderByPricePerNightAsc(hotelId);
    }

    @Transactional
    public RoomType updateRoomType(String roomTypeId, RoomTypeRequest request) {
        RoomType roomType = roomTypeRepository.findByIdForUpdate(roomTypeId)
                .orElseThrow(() -> new ResourceNotFoundException("Room type not found: " + roomTypeId));
        if (request.totalRooms() < maxConcurrentBookings(roomTypeId)) {
            throw new BookingConflictException("Room inventory cannot be lower than rooms already reserved");
        }
        List<HotelBooking> activeBookings = bookingRepository.findByRoomTypeIdAndStatusIn(
                roomTypeId, RESERVING_STATUSES);
        if (activeBookings.stream().anyMatch(booking ->
                booking.getGuests() > request.maxGuests() * booking.getRooms())) {
            throw new BookingConflictException("Guest capacity cannot be lowered below an existing reservation");
        }
        int previousTotalRooms = roomType.getTotalRooms();
        roomType.updateFrom(new RoomType(
                roomTypeId, roomType.getHotelId(), request.name().trim(),
                request.description(), request.maxGuests(), request.totalRooms(),
                request.pricePerNight()));
        resizePhysicalInventory(roomType, previousTotalRooms, request.totalRooms());
        return roomTypeRepository.save(roomType);
    }

    @Transactional
    public void deleteRoomType(String roomTypeId) {
        RoomType roomType = roomTypeRepository.findByIdForUpdate(roomTypeId)
                .orElseThrow(() -> new ResourceNotFoundException("Room type not found: " + roomTypeId));
        if (bookingRepository.existsByRoomTypeId(roomTypeId)) {
            throw new BookingConflictException("Room types with booking history cannot be deleted");
        }
        hotelRoomRepository.deleteAll(hotelRoomRepository.findByRoomTypeIdOrderByRoomNumberAsc(roomTypeId));
        roomTypeRepository.delete(roomType);
    }

    @Transactional(readOnly = true)
    public List<AvailabilityResponse> findAvailability(String hotelId, LocalDate checkIn,
                                                       LocalDate checkOut, int guests) {
        validateDates(checkIn, checkOut);
        if (guests < 1) throw new InvalidBookingException("At least one guest is required");
        return getRoomTypes(hotelId).stream()
                .filter(roomType -> roomType.getMaxGuests() >= guests)
                .map(roomType -> availability(roomType, checkIn, checkOut))
                .filter(item -> item.availableRooms() > 0)
                .toList();
    }

    @Transactional
    public HotelBooking createBooking(String userId, BookingRequest request) {
        return createBooking(userId, null, request);
    }

    @Transactional
    public HotelBooking createBooking(String userId, String guestEmail, BookingRequest request) {
        validateDates(request.checkIn(), request.checkOut());
        if (request.guests() < 1 || request.rooms() < 1) {
            throw new InvalidBookingException("Guests and rooms must be at least one");
        }
        RoomType roomType = roomTypeRepository.findByIdForUpdate(request.roomTypeId())
                .orElseThrow(() -> new ResourceNotFoundException("Room type not found: " + request.roomTypeId()));
        if (request.guests() > roomType.getMaxGuests() * request.rooms()) {
            throw new InvalidBookingException("Guest count exceeds the selected rooms' capacity");
        }
        long reserved = bookingRepository.countReservedRooms(
                roomType.getId(), request.checkIn(), request.checkOut(), RESERVING_STATUSES);
        int available = availableRoomCount(roomType, reserved);
        if (request.rooms() > available) {
            throw new BookingConflictException("Only " + Math.max(available, 0) + " room(s) are available for those dates");
        }
        HotelBooking booking = new HotelBooking(
                UUID.randomUUID().toString(), roomType.getId(), roomType.getHotelId(),
                userId, request.checkIn(), request.checkOut(), request.guests(), request.rooms(),
                roomType.getPricePerNight(), BookingStatus.PENDING, Instant.now());
        booking.setGuestEmail(guestEmail);
        return bookingRepository.save(booking);
    }

    @Transactional(readOnly = true)
    public List<HotelBooking> getMyBookings(String userId) {
        return bookingRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    @Transactional(readOnly = true)
    public List<HotelBooking> getAllBookings() {
        return bookingRepository.findAllByOrderByCreatedAtDesc();
    }

    @Transactional
    public HotelBooking changeStatus(String bookingId, BookingStatus status) {
        if (status != BookingStatus.CONFIRMED && status != BookingStatus.CANCELLED) {
            throw new InvalidBookingException("Use the check-in and check-out actions for stay status changes");
        }
        HotelBooking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found: " + bookingId));
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            throw new BookingConflictException("Cancelled bookings cannot be changed");
        }
        roomTypeRepository.findByIdForUpdate(booking.getRoomTypeId())
                .orElseThrow(() -> new ResourceNotFoundException("Room type not found: " + booking.getRoomTypeId()));
        if (status == BookingStatus.CONFIRMED && booking.getStatus() != BookingStatus.PENDING) {
            throw new BookingConflictException("Only pending bookings can be confirmed");
        }
        if (status == BookingStatus.CANCELLED
                && (booking.getStatus() == BookingStatus.CHECKED_IN
                || booking.getStatus() == BookingStatus.CHECKED_OUT)) {
            throw new BookingConflictException("A guest who has checked in cannot be cancelled");
        }
        if (status == BookingStatus.CONFIRMED) {
            assignRoomsToBooking(booking);
        }
        if (status == BookingStatus.CANCELLED) {
            booking.setAssignedRoomNumbers(List.of());
        }
        booking.setStatus(status);
        bookingRepository.save(booking);
        publishBookingStatusEvent(booking);
        return booking;
    }

    @Transactional
    public HotelBooking assignRooms(String bookingId) {
        HotelBooking booking = findBookingForUpdate(bookingId);
        roomTypeRepository.findByIdForUpdate(booking.getRoomTypeId())
                .orElseThrow(() -> new ResourceNotFoundException("Room type not found: " + booking.getRoomTypeId()));
        if (booking.getStatus() != BookingStatus.CONFIRMED || !booking.getAssignedRoomNumbers().isEmpty()) {
            throw new BookingConflictException("Only confirmed bookings without assigned rooms can be assigned");
        }
        assignRoomsToBooking(booking);
        return bookingRepository.save(booking);
    }

    @Transactional
    public void cancelMyBooking(String userId, String bookingId) {
        HotelBooking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found: " + bookingId));
        if (!booking.getUserId().equals(userId)) {
            throw new AccessDeniedException("You can only cancel your own bookings");
        }
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            throw new BookingConflictException("This booking is already cancelled");
        }
        if (booking.getStatus() == BookingStatus.CHECKED_IN || booking.getStatus() == BookingStatus.CHECKED_OUT) {
            throw new BookingConflictException("A guest who has checked in cannot be cancelled");
        }
        if (!booking.getCheckIn().isAfter(LocalDate.now())) {
            throw new BookingConflictException("Bookings cannot be cancelled on or after check-in");
        }
        booking.setAssignedRoomNumbers(List.of());
        booking.setStatus(BookingStatus.CANCELLED);
        bookingRepository.save(booking);
        publishBookingStatusEvent(booking);
    }

    @Transactional
    public HotelBooking checkIn(String bookingId) {
        HotelBooking booking = findBookingForUpdate(bookingId);
        roomTypeRepository.findByIdForUpdate(booking.getRoomTypeId())
                .orElseThrow(() -> new ResourceNotFoundException("Room type not found: " + booking.getRoomTypeId()));
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new BookingConflictException("Only confirmed bookings can be checked in");
        }
        LocalDate today = LocalDate.now();
        if (today.isBefore(booking.getCheckIn()) || !today.isBefore(booking.getCheckOut())) {
            throw new BookingConflictException("Check-in is only allowed during the reserved stay dates");
        }
        if (booking.getAssignedRoomNumbers().size() != booking.getRooms()) {
            throw new BookingConflictException("This booking does not have all rooms assigned");
        }
        List<HotelRoom> rooms = hotelRoomRepository.findByRoomTypeIdOrderByRoomNumberAsc(booking.getRoomTypeId());
        Map<String, HotelRoom> roomsByNumber = new HashMap<>();
        rooms.forEach(room -> roomsByNumber.put(room.getRoomNumber(), room));
        for (String roomNumber : booking.getAssignedRoomNumbers()) {
            HotelRoom room = roomsByNumber.get(roomNumber);
            if (room == null || room.getStatus() != RoomUnitStatus.AVAILABLE) {
                throw new BookingConflictException("Assigned room " + roomNumber + " is not available for check-in");
            }
            room.setStatus(RoomUnitStatus.OCCUPIED);
        }
        booking.setStatus(BookingStatus.CHECKED_IN);
        booking.setCheckedInAt(Instant.now());
        bookingRepository.save(booking);
        publishBookingStatusEvent(booking);
        return booking;
    }

    @Transactional
    public HotelBooking checkOut(String bookingId) {
        HotelBooking booking = findBookingForUpdate(bookingId);
        roomTypeRepository.findByIdForUpdate(booking.getRoomTypeId())
                .orElseThrow(() -> new ResourceNotFoundException("Room type not found: " + booking.getRoomTypeId()));
        if (booking.getStatus() != BookingStatus.CHECKED_IN) {
            throw new BookingConflictException("Only checked-in bookings can be checked out");
        }
        if (LocalDate.now().isBefore(booking.getCheckOut())) {
            throw new BookingConflictException("Check-out is only allowed on or after the reserved check-out date");
        }
        List<HotelRoom> rooms = hotelRoomRepository.findByRoomTypeIdOrderByRoomNumberAsc(booking.getRoomTypeId());
        Set<String> assigned = new HashSet<>(booking.getAssignedRoomNumbers());
        rooms.stream()
                .filter(room -> assigned.contains(room.getRoomNumber()))
                .forEach(room -> room.setStatus(RoomUnitStatus.CLEANING));
        booking.setStatus(BookingStatus.CHECKED_OUT);
        booking.setCheckedOutAt(Instant.now());
        return bookingRepository.save(booking);
    }

    @Transactional
    public HotelRoom changeRoomUnitStatus(String roomId, RoomUnitStatus requestedStatus) {
        HotelRoom existing = hotelRoomRepository.findById(roomId)
                .orElseThrow(() -> new ResourceNotFoundException("Physical room not found: " + roomId));
        roomTypeRepository.findByIdForUpdate(existing.getRoomTypeId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Room type not found: " + existing.getRoomTypeId()));
        HotelRoom room = hotelRoomRepository.findByIdForUpdate(roomId)
                .orElseThrow(() -> new ResourceNotFoundException("Physical room not found: " + roomId));
        if (requestedStatus == RoomUnitStatus.OCCUPIED) {
            throw new InvalidBookingException("Occupied status is managed by guest check-in");
        }
        if (room.getStatus() == RoomUnitStatus.OCCUPIED) {
            throw new BookingConflictException("An occupied room cannot be put into housekeeping or maintenance");
        }
        if (requestedStatus == RoomUnitStatus.AVAILABLE
                && room.getStatus() != RoomUnitStatus.CLEANING) {
            throw new BookingConflictException("Only rooms in cleaning can be marked available");
        }
        if (requestedStatus == RoomUnitStatus.MAINTENANCE
                && room.getStatus() == RoomUnitStatus.MAINTENANCE) {
            throw new BookingConflictException("This room is already under maintenance");
        }
        if (requestedStatus == RoomUnitStatus.CLEANING
                && room.getStatus() == RoomUnitStatus.CLEANING) {
            throw new BookingConflictException("This room is already in cleaning");
        }
        if (requestedStatus != RoomUnitStatus.AVAILABLE
                && hasUpcomingAssignment(room.getRoomTypeId(), room.getRoomNumber())) {
            throw new BookingConflictException("A room assigned to an upcoming stay cannot be taken out of service");
        }
        room.setStatus(requestedStatus);
        return hotelRoomRepository.save(room);
    }

    @Transactional(readOnly = true)
    public OccupancyDashboardResponse getOccupancyDashboard() {
        LocalDate today = LocalDate.now();
        List<HotelRoom> rooms = hotelRoomRepository.findAll();
        Map<String, RoomType> roomTypes = new HashMap<>();
        roomTypeRepository.findAll().forEach(type -> roomTypes.put(type.getId(), type));
        List<RoomOccupancyResponse> roomRows = rooms.stream()
                .map(room -> {
                    RoomType type = roomTypes.get(room.getRoomTypeId());
                    return new RoomOccupancyResponse(room.getId(), type.getHotelId(), type.getId(),
                            type.getName(), room.getRoomNumber(), room.getStatus());
                })
                .toList();
        return new OccupancyDashboardResponse(
                today,
                bookingRepository.countByArrivalDateAndStatusIn(today, List.of(BookingStatus.CONFIRMED)),
                bookingRepository.countByDepartureDateAndStatusIn(today, List.of(BookingStatus.CHECKED_IN)),
                rooms.stream().filter(room -> room.getStatus() == RoomUnitStatus.OCCUPIED).count(),
                roomRows);
    }

    private AvailabilityResponse availability(RoomType roomType, LocalDate checkIn, LocalDate checkOut) {
        int reserved = Math.toIntExact(bookingRepository.countReservedRooms(
                roomType.getId(), checkIn, checkOut, RESERVING_STATUSES));
        return new AvailabilityResponse(
                roomType.getId(), roomType.getHotelId(), roomType.getName(), roomType.getDescription(),
                roomType.getMaxGuests(), roomType.getTotalRooms(),
                Math.max(0, Math.min(availableRoomCount(roomType, reserved),
                        roomType.getTotalRooms() - reserved)), reserved,
                roomType.getPricePerNight(), checkIn, checkOut);
    }

    private int availableRoomCount(RoomType roomType, long reserved) {
        int serviceablePhysicalRooms = hotelRoomRepository
                .findByRoomTypeIdAndStatusOrderByRoomNumberDesc(roomType.getId(), RoomUnitStatus.AVAILABLE)
                .size();
        return Math.max(0, Math.min(serviceablePhysicalRooms,
                roomType.getTotalRooms() - Math.toIntExact(reserved)));
    }

    private boolean hasUpcomingAssignment(String roomTypeId, String roomNumber) {
        LocalDate today = LocalDate.now();
        return bookingRepository.findByRoomTypeIdAndStatusIn(roomTypeId, ASSIGNED_STATUSES).stream()
                .anyMatch(booking -> booking.getCheckOut().isAfter(today)
                        && booking.getAssignedRoomNumbers().contains(roomNumber));
    }

    private void assignRoomsToBooking(HotelBooking booking) {
        List<HotelBooking> overlapping = bookingRepository.findOverlappingBookings(
                booking.getRoomTypeId(), ASSIGNED_STATUSES, booking.getCheckOut(), booking.getCheckIn());
        Set<String> assigned = new HashSet<>();
        int legacyUnassignedRooms = 0;
        for (HotelBooking existing : overlapping) {
            if (existing.getId().equals(booking.getId())) {
                continue;
            }
            assigned.addAll(existing.getAssignedRoomNumbers());
            legacyUnassignedRooms += Math.max(0, existing.getRooms() - existing.getAssignedRoomNumbers().size());
        }
        List<HotelRoom> availableRooms = hotelRoomRepository
                .findByRoomTypeIdOrderByRoomNumberAsc(booking.getRoomTypeId()).stream()
                .filter(room -> room.getStatus() == RoomUnitStatus.AVAILABLE)
                .filter(room -> !assigned.contains(room.getRoomNumber()))
                .toList();
        if (availableRooms.size() - legacyUnassignedRooms < booking.getRooms()) {
            throw new BookingConflictException("There are not enough unassigned physical rooms for these dates");
        }
        booking.setAssignedRoomNumbers(availableRooms.stream()
                .limit(booking.getRooms())
                .map(HotelRoom::getRoomNumber)
                .toList());
    }

    private HotelBooking findBookingForUpdate(String bookingId) {
        return bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found: " + bookingId));
    }

    private void publishBookingStatusEvent(HotelBooking booking) {
        if (booking.getStatus() == BookingStatus.CONFIRMED
                || booking.getStatus() == BookingStatus.CANCELLED
                || booking.getStatus() == BookingStatus.CHECKED_IN) {
            eventPublisher.publishEvent(new BookingStatusChangedEvent(
                    booking.getId(), booking.getGuestEmail(), booking.getHotelId(), booking.getRoomTypeId(),
                    booking.getCheckIn(), booking.getCheckOut(), booking.getGuests(), booking.getRooms(),
                    booking.getPricePerNight(), booking.getAssignedRoomNumbers(), booking.getStatus()));
        }
    }

    private void resizePhysicalInventory(RoomType roomType, int previousSize, int newSize) {
        if (newSize > previousSize) {
            for (int roomNumber = previousSize + 1; roomNumber <= newSize; roomNumber++) {
                hotelRoomRepository.save(new HotelRoom(
                        UUID.randomUUID().toString(), roomType.getId(),
                        "R" + String.format("%03d", roomNumber), RoomUnitStatus.AVAILABLE));
            }
        } else if (newSize < previousSize) {
            List<HotelRoom> removable = hotelRoomRepository.findByRoomTypeIdAndStatusOrderByRoomNumberDesc(
                    roomType.getId(), RoomUnitStatus.AVAILABLE);
            int toRemove = previousSize - newSize;
            if (removable.size() < toRemove) {
                throw new BookingConflictException("Occupied physical rooms cannot be removed from inventory");
            }
            hotelRoomRepository.deleteAll(removable.subList(0, toRemove));
        }
    }

    private int maxConcurrentBookings(String roomTypeId) {
        return bookingRepository.findByRoomTypeIdAndStatusIn(roomTypeId, RESERVING_STATUSES).stream()
                .map(HotelBooking::getCheckIn)
                .distinct()
                .mapToInt(day -> Math.toIntExact(bookingRepository.countReservedRooms(
                        roomTypeId, day, day.plusDays(1), RESERVING_STATUSES)))
                .max()
                .orElse(0);
    }

    private void validateDates(LocalDate checkIn, LocalDate checkOut) {
        if (checkIn == null || checkOut == null) {
            throw new InvalidBookingException("Check-in and check-out dates are required");
        }
        if (checkIn.isBefore(LocalDate.now())) {
            throw new InvalidBookingException("Check-in date cannot be in the past");
        }
        if (!checkOut.isAfter(checkIn)) {
            throw new InvalidBookingException("Check-out date must be after check-in date");
        }
    }
}