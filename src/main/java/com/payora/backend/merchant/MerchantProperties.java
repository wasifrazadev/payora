package com.payora.backend.merchant;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "app.merchant")
public record MerchantProperties(@DefaultValue("false") boolean autoApprove) {}