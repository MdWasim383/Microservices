package com.wasim.hotel.services;

import com.wasim.hotel.entities.BookingStatus;
import com.wasim.hotel.entities.EmailNotificationStatus;
import com.wasim.hotel.entities.HotelBooking;
import com.wasim.hotel.entites.Hotel;
import com.wasim.hotel.entities.RoomType;
import com.wasim.hotel.events.BookingStatusChangedEvent;
import com.wasim.hotel.repositories.HotelRepository;
import com.wasim.hotel.repositories.HotelBookingRepository;
import com.wasim.hotel.repositories.RoomTypeRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingEmailNotificationServiceTest {

    @Mock
    private JavaMailSender mailSender;

    @Mock
    private HotelRepository hotelRepository;

    @Mock
    private RoomTypeRepository roomTypeRepository;

    @Mock
    private HotelBookingRepository bookingRepository;

    @Test
    void sendsConfirmationWithStayAndRoomDetails() {
        BookingEmailNotificationService service = new BookingEmailNotificationService(
                mailSenderProvider(), hotelRepository, roomTypeRepository, bookingRepository,
                true, "stays@example.com");
        BookingStatusChangedEvent event = new BookingStatusChangedEvent(
                "booking-1", "traveller@example.com", "hotel-1", "room-1",
                LocalDate.of(2027, 1, 10), LocalDate.of(2027, 1, 12),
                2, 1, new BigDecimal("125.00"), List.of("R001"), BookingStatus.CONFIRMED);
        when(hotelRepository.findById("hotel-1"))
                .thenReturn(Optional.of(new Hotel("hotel-1", "Harbor House", "Coast", null)));
        when(roomTypeRepository.findById("room-1"))
                .thenReturn(Optional.of(new RoomType("room-1", "hotel-1", "Queen", null, 2, 3,
                        new BigDecimal("125.00"))));
        HotelBooking booking = new HotelBooking(
                "booking-1", "room-1", "hotel-1", "account-1",
                event.checkIn(), event.checkOut(), 2, 1,
                new BigDecimal("125.00"), BookingStatus.CONFIRMED, java.time.Instant.now());
        when(bookingRepository.findById("booking-1")).thenReturn(Optional.of(booking));

        service.sendBookingStatusEmail(event);

        ArgumentCaptor<SimpleMailMessage> message = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(message.capture());
        assertTrue(message.getValue().getSubject().contains("confirmed"));
        assertTrue(message.getValue().getText().contains("Harbor House"));
        assertTrue(message.getValue().getText().contains("R001"));
        assertTrue(message.getValue().getText().contains("2027-01-10 to 2027-01-12"));
        assertEquals(EmailNotificationStatus.SENT, booking.getEmailNotificationStatus());
        assertNotNull(booking.getEmailNotificationSentAt());
    }

    @Test
    void doesNotSendEmailsWhenNotificationsAreDisabled() {
        BookingEmailNotificationService service = new BookingEmailNotificationService(
                mailSenderProvider(), hotelRepository, roomTypeRepository, bookingRepository,
                false, "stays@example.com");
        BookingStatusChangedEvent event = new BookingStatusChangedEvent(
                "booking-1", "traveller@example.com", "hotel-1", "room-1",
                LocalDate.now().plusDays(1), LocalDate.now().plusDays(2),
                1, 1, new BigDecimal("125.00"), List.of(), BookingStatus.CANCELLED);
        HotelBooking booking = new HotelBooking(
                "booking-1", "room-1", "hotel-1", "account-1",
                event.checkIn(), event.checkOut(), 1, 1,
                new BigDecimal("125.00"), BookingStatus.CANCELLED, java.time.Instant.now());
        when(bookingRepository.findById("booking-1")).thenReturn(Optional.of(booking));

        service.sendBookingStatusEmail(event);

        verify(mailSender, never()).send(org.mockito.ArgumentMatchers.any(SimpleMailMessage.class));
        assertEquals(EmailNotificationStatus.DISABLED, booking.getEmailNotificationStatus());
    }

    private ObjectProvider<JavaMailSender> mailSenderProvider() {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();
        beanFactory.addBean("mailSender", mailSender);
        return beanFactory.getBeanProvider(JavaMailSender.class);
    }
}
