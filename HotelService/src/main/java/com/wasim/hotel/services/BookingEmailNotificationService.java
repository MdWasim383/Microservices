package com.wasim.hotel.services;

import com.wasim.hotel.entities.BookingStatus;
import com.wasim.hotel.entities.EmailNotificationStatus;
import com.wasim.hotel.entities.HotelBooking;
import com.wasim.hotel.events.BookingStatusChangedEvent;
import com.wasim.hotel.repositories.HotelRepository;
import com.wasim.hotel.repositories.HotelBookingRepository;
import com.wasim.hotel.repositories.RoomTypeRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

import java.time.temporal.ChronoUnit;
import java.time.Instant;
import java.util.Locale;

@Service
public class BookingEmailNotificationService {

    private static final Logger LOGGER = LoggerFactory.getLogger(BookingEmailNotificationService.class);

    private final JavaMailSender mailSender;
    private final HotelRepository hotelRepository;
    private final RoomTypeRepository roomTypeRepository;
    private final HotelBookingRepository bookingRepository;
    private final boolean enabled;
    private final String fromAddress;

    public BookingEmailNotificationService(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            HotelRepository hotelRepository,
            RoomTypeRepository roomTypeRepository,
            HotelBookingRepository bookingRepository,
            @Value("${hotel.booking-emails.enabled:false}") boolean enabled,
            @Value("${hotel.booking-emails.from:noreply@example.com}") String fromAddress) {
        this.mailSender = mailSenderProvider.getIfAvailable();
        this.hotelRepository = hotelRepository;
        this.roomTypeRepository = roomTypeRepository;
        this.bookingRepository = bookingRepository;
        this.enabled = enabled;
        this.fromAddress = fromAddress;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void sendBookingStatusEmail(BookingStatusChangedEvent event) {
        if (event.guestEmail() == null || event.guestEmail().isBlank()) {
            updateNotificationStatus(event.bookingId(), EmailNotificationStatus.NO_EMAIL);
            return;
        }
        if (!enabled) {
            updateNotificationStatus(event.bookingId(), EmailNotificationStatus.DISABLED);
            return;
        }
        if (mailSender == null) {
            updateNotificationStatus(event.bookingId(), EmailNotificationStatus.FAILED);
            LOGGER.error("Unable to send {} email for booking {} because SMTP is not configured",
                    event.status(), event.bookingId());
            return;
        }
        String hotelName = hotelRepository.findById(event.hotelId())
                .map(hotel -> hotel.getName())
                .orElse("Stayfinder hotel");
        String roomTypeName = roomTypeRepository.findById(event.roomTypeId())
                .map(roomType -> roomType.getName())
                .orElse("reserved room");

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(event.guestEmail());
        message.setSubject(subjectFor(event.status()));
        message.setText(bodyFor(event, hotelName, roomTypeName));
        try {
            mailSender.send(message);
            updateNotificationStatus(event.bookingId(), EmailNotificationStatus.SENT);
        } catch (MailException exception) {
            updateNotificationStatus(event.bookingId(), EmailNotificationStatus.FAILED);
            LOGGER.error("Unable to send {} email for booking {}", event.status(), event.bookingId(), exception);
        }
    }

    private void updateNotificationStatus(String bookingId, EmailNotificationStatus status) {
        bookingRepository.findById(bookingId).ifPresent(booking -> {
            booking.setEmailNotificationStatus(status);
            if (status == EmailNotificationStatus.SENT
                    || status == EmailNotificationStatus.FAILED) {
                booking.setEmailNotificationSentAt(Instant.now());
            }
            bookingRepository.save(booking);
        });
    }

    private String subjectFor(BookingStatus status) {
        return switch (status) {
            case CONFIRMED -> "Your Stayfinder booking is confirmed";
            case CANCELLED -> "Your Stayfinder booking was cancelled";
            case CHECKED_IN -> "Check-in details for your Stayfinder stay";
            default -> throw new IllegalArgumentException("Unsupported booking email status: " + status);
        };
    }

    private String bodyFor(BookingStatusChangedEvent event, String hotelName, String roomTypeName) {
        StringBuilder body = new StringBuilder()
                .append("Booking ").append(event.bookingId()).append('\n')
                .append("Hotel: ").append(hotelName).append('\n')
                .append("Room type: ").append(roomTypeName).append('\n')
                .append("Dates: ").append(event.checkIn()).append(" to ").append(event.checkOut()).append('\n')
                .append("Guests: ").append(event.guests()).append('\n')
                .append("Rooms: ").append(event.rooms()).append('\n')
                .append("Price per night: ").append(event.pricePerNight()).append('\n')
                .append("Nights: ").append(ChronoUnit.DAYS.between(event.checkIn(), event.checkOut())).append('\n');

        if (event.status() == BookingStatus.CONFIRMED && !event.assignedRoomNumbers().isEmpty()) {
            body.append("Assigned rooms: ").append(String.join(", ", event.assignedRoomNumbers())).append('\n');
        }
        if (event.status() == BookingStatus.CHECKED_IN && !event.assignedRoomNumbers().isEmpty()) {
            body.append("Your room(s): ").append(String.join(", ", event.assignedRoomNumbers())).append('\n');
        }

        body.append('\n').append(supportingMessage(event.status()));
        return body.toString();
    }

    private String supportingMessage(BookingStatus status) {
        return switch (status) {
            case CONFIRMED -> "Your reservation is confirmed. We look forward to welcoming you.";
            case CANCELLED -> "Your reservation has been cancelled. Contact the property if you have questions.";
            case CHECKED_IN -> "Your check-in has been recorded. We hope you enjoy your stay.";
            default -> status.name().toLowerCase(Locale.ROOT);
        };
    }
}
