package com.trackinv.dto;
import com.trackinv.model.AssetType;
import com.trackinv.model.TransactionType;
import java.time.*;
import java.util.List;

/** Decimal values are strings so no browser or spreadsheet can truncate a recovery file. */
public record PortfolioBackup(String format, int version, Instant exportedAt, Details portfolio,
                              List<AssetData> assets, List<TradeData> transactions, List<PlanData> contributions,
                              List<CompletionData> completions, List<WatchData> watchlist) {
    public record Details(String name,String description,String goalAmount,LocalDate goalDate,String goalCurrency) { }
    public record AssetData(Long key,String name,String identifier,AssetType assetType,String platform,String currency,String marketSymbol,String targetWeight) { }
    public record TradeData(Long key,Long assetKey,TransactionType type,LocalDate date,LocalTime time,String quantity,String unitPrice,String fees,String taxes,String totalAmount,Boolean totalAmountEstimated,Boolean dateIsOrderDate,String importReference,String notes) { }
    public record PlanData(Long key,String name,String amount,String currency,LocalDate startDate,LocalDate endDate,Boolean active,Long assetKey) { }
    public record CompletionData(Long planKey,Long transactionKey,LocalDate month,LocalDate dueDate,String plannedAmount) { }
    public record WatchData(Long key,String name,String symbol,String currency,String notes) { }
    public record Preview(String digest,String name,int assets,int transactions,int contributions,int completions,int watchlist,Long restoredPortfolioId,List<String> warnings) { }
    public record Restored(Long portfolioId,String name,boolean alreadyRestored) { }
}
