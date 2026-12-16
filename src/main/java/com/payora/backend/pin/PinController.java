package com.payora.backend.pin;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.payora.backend.common.JsonResponse;
import com.payora.backend.pin.dto.ChangePinRequest;
import com.payora.backend.pin.dto.PinStatusDto;
import com.payora.backend.pin.dto.ResetPinRequest;
import com.payora.backend.pin.dto.SetPinRequest;
import com.payora.backend.security.jwt.AuthenticatedUser;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/pin")
public class PinController {

    private final PinService pinService;

    public PinController(PinService pinService) {
        this.pinService = pinService;
    }

    @GetMapping
    public JsonResponse<PinStatusDto> status(@AuthenticationPrincipal AuthenticatedUser principal) {
        return JsonResponse.success(pinService.getStatus(principal.id()));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public JsonResponse<Void> set(
        @AuthenticationPrincipal AuthenticatedUser usr, 
        @Valid @RequestBody SetPinRequest dto
    ) {
        pinService.setPin(usr.id(), dto);
        return JsonResponse.success("PIN set successfully", null);
    }

    @PutMapping
    public JsonResponse<Void> change(
        @AuthenticationPrincipal AuthenticatedUser usr, 
        @Valid @RequestBody ChangePinRequest dto
    ) {
        pinService.changePin(usr.id(), dto);
        return JsonResponse.success("PIN changed successfully", null);
    }

    @PostMapping("/reset")
    public JsonResponse<Void> reset(
        @AuthenticationPrincipal AuthenticatedUser usr, 
        @Valid @RequestBody ResetPinRequest dto
    ) {
        pinService.resetPin(usr.id(), dto);
        return JsonResponse.success("PIN reset successfully", null);
    }
}