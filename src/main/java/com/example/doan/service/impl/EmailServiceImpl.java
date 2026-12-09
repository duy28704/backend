package com.example.doan.service.impl;

import com.example.doan.service.EmailService;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class EmailServiceImpl implements EmailService {

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Value("${spring.mail.username:}")
    private String fromEmail;

    @Override
    public void sendOtp(String toEmail, String otpCode) {
        log.info("==================================================");
        log.info("MÃ OTP XÁC THỰC GỬI ĐẾN {}: {}", toEmail, otpCode);
        log.info("==================================================");

        if (mailSender == null) {
            log.error("JavaMailSender chưa được cấu hình. Không thể gửi email OTP đến {}", toEmail);
            throw new RuntimeException("Hệ thống chưa cấu hình dịch vụ gửi email OTP. Vui lòng liên hệ quản trị viên.");
        }

        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");

            if (fromEmail != null && !fromEmail.isBlank()) {
                helper.setFrom(fromEmail.trim(), "NEXUS Tech");
            }
            helper.setTo(toEmail);
            helper.setSubject("Mã xác thực OTP NEXUS Tech");
            helper.setText(buildOtpHtml(otpCode), true);

            mailSender.send(mimeMessage);
            log.info("Đã gửi email OTP thực tế đến: {}", toEmail);
        } catch (Exception e) {
            log.error("Không thể gửi email OTP đến {}: {}", toEmail, e.getMessage(), e);
            throw new RuntimeException("Không thể gửi mã OTP đến email " + toEmail + ". Vui lòng kiểm tra địa chỉ email hoặc thử lại sau.");
        }
    }

    private String buildOtpHtml(String otpCode) {
        return """
                <div style="font-family:'Segoe UI',Arial,sans-serif;background-color:#f8fafc;padding:24px;">
                  <div style="max-width:520px;margin:0 auto;background:#ffffff;border-radius:12px;border:1px solid #e2e8f0;overflow:hidden;">
                    <div style="background:linear-gradient(135deg,#1d4ed8,#4f46e5);padding:20px 24px;color:#ffffff;">
                      <div style="font-size:18px;font-weight:700;letter-spacing:0.5px;">NEXUS TECH</div>
                      <div style="font-size:12px;color:#dbeafe;margin-top:4px;">Xác thực bảo mật tài khoản</div>
                    </div>
                    <div style="padding:24px;color:#1e293b;line-height:1.6;">
                      <p style="margin:0 0 12px 0;">Xin chào,</p>
                      <p style="margin:0 0 16px 0;">Đây là mã xác thực OTP một lần (One-Time Password) dành cho tài khoản của bạn tại <strong>NEXUS Tech</strong>:</p>
                      <div style="text-align:center;margin:20px 0;">
                        <span style="display:inline-block;padding:14px 28px;font-size:28px;font-weight:700;letter-spacing:8px;color:#1d4ed8;background:#eff6ff;border:1px dashed #93c5fd;border-radius:10px;">%s</span>
                      </div>
                      <p style="margin:0 0 8px 0;font-size:14px;">Mã OTP này có hiệu lực trong vòng <strong>5 phút</strong>.</p>
                      <p style="margin:0;font-size:13px;color:#64748b;">Vui lòng không chia sẻ mã này cho bất kỳ ai. Nếu bạn không thực hiện yêu cầu này, hãy bỏ qua email.</p>
                    </div>
                    <div style="background:#f1f5f9;padding:12px 24px;font-size:12px;color:#64748b;text-align:center;">
                      © NEXUS Tech Storefront · Email tự động, vui lòng không trả lời.
                    </div>
                  </div>
                </div>
                """.formatted(otpCode);
    }
}
