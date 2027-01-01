package com.jjoaooliveira.shortener.click.usecase;

import com.jjoaooliveira.shortener.click.domain.DeviceType;

public record DeviceClicksDTO(DeviceType deviceType, long clicks) {
}
