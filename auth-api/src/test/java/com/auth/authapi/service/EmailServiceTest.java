package com.auth.authapi.service;

import jakarta.mail.Session;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.javamail.JavaMailSender;
import jakarta.mail.MessagingException;

import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmailServiceTest {

    @Mock
    private JavaMailSender mailSender;

    @InjectMocks
    private EmailService emailService;

    @Test
    void sendVerificationEmailBuildsAndSendsExpectedMessage() throws Exception {
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(message);

        emailService.sendVerificationEmail(
                "user@example.com",
                "https://auth.example.com/api/auth/verify?token=sample"
        );

        assertEquals("Email Verification", message.getSubject());
        assertEquals("user@example.com", message.getRecipients(MimeMessage.RecipientType.TO)[0].toString());
        assertTrue(messageContent(message).contains(
                "https://auth.example.com/api/auth/verify?token=sample"));
        verify(mailSender).send(message);
    }

    @Test
    void sendVerificationEmailPropagatesMessageCreationFailureWithoutSending() throws Exception {
        MimeMessage message = org.mockito.Mockito.mock(MimeMessage.class);
        MessagingException failure = new MessagingException("setting sender failed");
        when(mailSender.createMimeMessage()).thenReturn(message);
        doThrow(failure).when(message).setFrom(org.mockito.ArgumentMatchers.any(InternetAddress.class));

        MessagingException thrown = assertThrows(
                MessagingException.class,
                () -> emailService.sendVerificationEmail("user@example.com", "https://example.com/verify")
        );

        assertEquals(failure, thrown);
        verify(mailSender, never()).send(org.mockito.ArgumentMatchers.any(MimeMessage.class));
    }

    private String messageContent(Part part) throws Exception {
        Object content = part.getContent();
        if (content instanceof Multipart multipart) {
            StringBuilder result = new StringBuilder();
            for (int i = 0; i < multipart.getCount(); i++) {
                result.append(messageContent(multipart.getBodyPart(i)));
            }
            return result.toString();
        }
        return content.toString();
    }
}
