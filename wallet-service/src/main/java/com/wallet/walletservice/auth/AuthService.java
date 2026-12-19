package com.wallet.walletservice.auth;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.wallet.walletservice.common.exception.ApiException;
import com.wallet.walletservice.user.Role;
import com.wallet.walletservice.user.User;
import com.wallet.walletservice.user.UserRepository;
import com.wallet.walletservice.user.UserStatus;
import com.wallet.walletservice.wallet.Wallet;
import com.wallet.walletservice.wallet.WalletRepository;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository,
                       WalletRepository walletRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService) {
        this.userRepository = userRepository;
        this.walletRepository = walletRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional
    public RegisterResponse register(RegisterRequest req) {
        String email = req.email().trim().toLowerCase();
        String phone = (req.phone() == null || req.phone().isBlank())
                ? null : req.phone().trim();

        if (userRepository.existsByEmail(email)) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "EMAIL_ALREADY_EXISTS", "Email is already registered");
        }
        if (phone != null && userRepository.existsByPhone(phone)) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "PHONE_ALREADY_EXISTS", "Phone is already registered");
        }

        User user = new User(req.name().trim(), email, phone,
                passwordEncoder.encode(req.password()), Role.USER);
        userRepository.save(user);

        Wallet wallet = walletRepository.save(new Wallet(user));

        return new RegisterResponse(user.getId(), user.getName(),
                user.getEmail(), wallet.getId(), wallet.getBalance());
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest req) {
        String email = req.email().trim().toLowerCase();

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED,
                        "INVALID_CREDENTIALS", "Invalid email or password"));

        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED,
                    "INVALID_CREDENTIALS", "Invalid email or password");
        }
        if (user.getStatus() == UserStatus.BLOCKED) {
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "USER_BLOCKED", "Your account is blocked");
        }

        String token = jwtService.generateAccessToken(user);
        return new LoginResponse(token, "Bearer", jwtService.getExpirySeconds());
    }
}