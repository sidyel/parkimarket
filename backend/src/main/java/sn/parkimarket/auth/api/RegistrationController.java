package sn.parkimarket.auth.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.auth.application.RegistrationService;

/** F-CLI-01 : inscription et validation par code. Routes ouvertes aux visiteurs. */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Registration")
public class RegistrationController {

    private final RegistrationService registrations;

    @GetMapping(path = "/public/registration-options", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getRegistrationOptions")
    public RegistrationOptionsResponse getRegistrationOptions() {
        return RegistrationOptionsResponse.of(registrations.options());
    }

    @PostMapping(path = "/auth/register", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(operationId = "register", summary = "Inscription, envoie un code (F-CLI-01)")
    public RegistrationResponse register(
            @Valid @RequestBody RegisterRequest request, @Parameter(hidden = true) HttpServletRequest http) {
        return RegistrationResponse.of(registrations.register(request.toCommand(), http.getRemoteAddr()));
    }

    @PostMapping("/auth/verify-otp")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "verifyOtp", summary = "Valide l'inscription (F-CLI-01, SEC-05)")
    public void verifyOtp(@Valid @RequestBody VerifyOtpRequest request) {
        registrations.verify(request.registrationId(), request.code());
    }

    @PostMapping(path = "/auth/resend-otp", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "resendOtp", summary = "Nouvel envoi du code (SEC-04)")
    public RegistrationResponse resendOtp(
            @Valid @RequestBody ResendOtpRequest request, @Parameter(hidden = true) HttpServletRequest http) {
        return RegistrationResponse.of(registrations.resend(request.registrationId(), http.getRemoteAddr()));
    }
}
