package com.trackinv.dto;
public record AuthStatusResponse(boolean initialized,boolean setupConfigured,boolean registrationEnabled,
                                 long sessionIdleSeconds,long sessionAbsoluteSeconds) { }
