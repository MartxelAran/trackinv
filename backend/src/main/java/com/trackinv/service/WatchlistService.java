package com.trackinv.service;
import com.trackinv.dto.*;
import com.trackinv.model.WatchlistItem;
import com.trackinv.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDate;
import java.util.*;

@Service
public class WatchlistService {
    private final WatchlistItemRepository items;
    private final PortfolioContext context;
    private final MarketDailyPriceRepository prices;
    private final MarketSymbolMetadataRepository metadata;
    private final MarketDataService market;
    public WatchlistService(WatchlistItemRepository items, PortfolioContext context, MarketDailyPriceRepository prices, MarketSymbolMetadataRepository metadata, MarketDataService market) {
        this.items=items; this.context=context; this.prices=prices; this.metadata=metadata; this.market=market;
    }
    @Transactional(readOnly=true) public List<WatchlistResponse> list() {
        return items.findByPortfolioIdOrderByCreatedAtDescIdDesc(context.id()).stream().map(this::response).toList();
    }
    @Transactional public WatchlistResponse create(WatchlistRequest input) {
        String symbol=input.symbol().trim().toUpperCase(Locale.ROOT);
        if (items.existsByPortfolioIdAndSymbolAndCurrency(context.id(), symbol, input.currency())) throw new ResponseStatusException(HttpStatus.CONFLICT,"Este producto ya está en tu lista de seguimiento.");
        var item=new WatchlistItem(); item.setPortfolio(context.portfolio()); item.setName(input.name().trim()); item.setSymbol(symbol); item.setCurrency(input.currency()); item.setNotes(input.notes());
        try { return response(items.saveAndFlush(item)); }
        catch (org.springframework.dao.DataIntegrityViolationException exception) { throw new ResponseStatusException(HttpStatus.CONFLICT,"Este producto ya está en tu lista de seguimiento."); }
    }
    @Transactional public void delete(Long id) { items.delete(owned(id)); }
    public MarketHistoryResponse history(Long id) { var item=owned(id); return market.getWatchlistHistory(item.getSymbol(),item.getCurrency(),item.getName()); }
    private WatchlistItem owned(Long id) { return items.findByIdAndPortfolioId(id,context.id()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Producto no encontrado en esta cartera.")); }
    private WatchlistResponse response(WatchlistItem item) {
        var meta=metadata.findById(item.getSymbol()).orElse(null);
        String currency=meta!=null && meta.getCurrency()!=null ? meta.getCurrency():item.getCurrency();
        var latest=prices.findFirstBySymbolAndCurrencyOrderByPriceDateDesc(item.getSymbol(),currency).orElse(null);
        String warning=meta==null?null:meta.getHistoryWarning();
        if(latest==null) warning="Sin cotizaciones guardadas. Abre la curva para consultar el histórico.";
        else if(latest.getPriceDate().isBefore(LocalDate.now().minusDays(7)) || latest.getPriceDate().isAfter(LocalDate.now())) warning="Cotización antigua o con fecha futura. Revisa la fecha antes de usarla.";
        return new WatchlistResponse(item.getId(),item.getName(),item.getSymbol(),item.getCurrency(),item.getNotes(),latest==null?null:latest.getPriceDate(),latest==null?null:latest.getClose(),currency,warning,item.getCreatedAt());
    }
}
