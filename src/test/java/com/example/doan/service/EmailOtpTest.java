package com.example.doan.service;

import com.example.doan.entity.Otp;
import com.example.doan.entity.User;
import com.example.doan.repository.OtpRepository;
import com.example.doan.repository.UserRepository;
import com.example.doan.response.ApiResponse;
import com.example.doan.service.impl.EmailServiceImpl;
import com.example.doan.util.JwtUtil;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailOtpTest {

    @Mock
    private JavaMailSender mailSender;

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtUtil jwtUtil;

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private EmailService emailService;

    @Mock
    private OtpRepository otpRepository;

    @Mock
    private TurnstileService turnstileService;

    @InjectMocks
    private AuthService authService;

    @Test
    void sendOtp_success_sendsUtf8HtmlMimeMessage() throws Exception {
        EmailServiceImpl service = new EmailServiceImpl();
        ReflectionTestUtils.setField(service, "mailSender", mailSender);
        ReflectionTestUtils.setField(service, "fromEmail", "sender@nexus.vn");

        MimeMessage mimeMessage = new MimeMessage((Session) null);
        when(mailSender.createMimeMessage()).thenReturn(mimeMessage);

        service.sendOtp("customer@nexus.vn", "123456");

        ArgumentCaptor<MimeMessage> captor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, times(1)).send(captor.capture());

        MimeMessage sent = captor.getValue();
        assertEquals("Mã xác thực OTP NEXUS Tech", sent.getSubject());
        assertEquals("customer@nexus.vn", sent.getAllRecipients()[0].toString());
        String bodyText = extractTextContent(sent);
        assertTrue(bodyText.contains("123456"));
        assertTrue(bodyText.contains("NEXUS TECH"));
    }

    @Test
    void sendOtp_smtpFailure_throwsRuntimeException() {
        EmailServiceImpl service = new EmailServiceImpl();
        ReflectionTestUtils.setField(service, "mailSender", mailSender);
        ReflectionTestUtils.setField(service, "fromEmail", "sender@nexus.vn");

        MimeMessage mimeMessage = new MimeMessage((Session) null);
        when(mailSender.createMimeMessage()).thenReturn(mimeMessage);
        doThrow(new MailAuthenticationException("535 5.7.8 BadCredentials"))
                .when(mailSender).send(any(MimeMessage.class));

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> service.sendOtp("customer@nexus.vn", "654321"));

        assertTrue(ex.getMessage().contains("customer@nexus.vn"));
    }

    @Test
    void resendOtp_savesUserIdAndSendsOtp() {
        User user = User.builder()
                .userId(99L)
                .email("khach@nexus.vn")
                .role("CUSTOMER")
                .build();
        when(userRepository.findByEmail("khach@nexus.vn")).thenReturn(Optional.of(user));
        when(otpRepository.save(any(Otp.class))).thenAnswer(inv -> inv.getArgument(0));

        ApiResponse<Void> resp = authService.resendOtp("khach@nexus.vn");

        assertEquals(200, resp.getStatus());
        assertEquals("OTP_RESENT", resp.getMessage());

        ArgumentCaptor<Otp> otpCaptor = ArgumentCaptor.forClass(Otp.class);
        verify(otpRepository, times(1)).save(otpCaptor.capture());
        Otp saved = otpCaptor.getValue();
        assertEquals(99L, saved.getUserId());
        assertEquals("khach@nexus.vn", saved.getUsername());
        assertNotNull(saved.getCode());
        assertTrue(saved.getCode().matches("\\d{6}"));

        verify(emailService, times(1)).sendOtp("khach@nexus.vn", saved.getCode());
    }

    @Test
    void resendOtp_whenEmailFails_deletesSavedOtpAndRethrows() {
        User user = User.builder()
                .userId(99L)
                .email("khach@nexus.vn")
                .role("CUSTOMER")
                .build();
        when(userRepository.findByEmail("khach@nexus.vn")).thenReturn(Optional.of(user));

        Otp persisted = Otp.builder().otpId(500L).userId(99L).username("khach@nexus.vn").code("112233").build();
        when(otpRepository.save(any(Otp.class))).thenReturn(persisted);
        doThrow(new RuntimeException("SMTP failed")).when(emailService).sendOtp(eq("khach@nexus.vn"), anyString());

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> authService.resendOtp("khach@nexus.vn"));

        assertEquals("SMTP failed", ex.getMessage());
        verify(otpRepository, times(1)).delete(persisted);
    }

    private String extractTextContent(Part part) throws Exception {
        Object content = part.getContent();
        if (content instanceof String str) {
            return str;
        }
        if (content instanceof Multipart multipart) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < multipart.getCount(); i++) {
                sb.append(extractTextContent(multipart.getBodyPart(i)));
            }
            return sb.toString();
        }
        return "";
    }
}
