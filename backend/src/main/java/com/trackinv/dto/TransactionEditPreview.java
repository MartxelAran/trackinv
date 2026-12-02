package com.trackinv.dto;

public record TransactionEditPreview(TransactionPreviewResponse before, TransactionPreviewResponse after,
                                     String amountDifference, boolean amountChanged) { }
