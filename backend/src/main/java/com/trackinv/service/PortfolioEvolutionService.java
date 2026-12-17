package com.trackinv.service;

import com.trackinv.dto.PortfolioEvolutionResponse;
import com.trackinv.model.*;
import com.trackinv.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.math.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class PortfolioEvolutionService {
    private static final BigDecimal ZERO=BigDecimal.ZERO;
    private final AssetRepository assets;
    private final InvestmentTransactionRepository transactions;
    private final MarketDailyPriceRepository prices;
    private final MarketSymbolMetadataRepository metadata;
    private final PortfolioContext context;
    public PortfolioEvolutionService(AssetRepository assets, InvestmentTransactionRepository transactions, MarketDailyPriceRepository prices, MarketSymbolMetadataRepository metadata, PortfolioContext context) {
        this.assets=assets; this.transactions=transactions; this.prices=prices; this.metadata=metadata; this.context=context;
    }
    @Transactional(readOnly=true, isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public PortfolioEvolutionResponse evolution(LocalDate requestedFrom, LocalDate requestedTo) {
        return evolution(context.id(), requestedFrom, requestedTo, false);
    }

    PortfolioEvolutionResponse wealthEvolution(Portfolio portfolio, LocalDate from, LocalDate to) {
        return evolution(portfolio.getId(), from, to, true);
    }

    private PortfolioEvolutionResponse evolution(Long id, LocalDate requestedFrom, LocalDate requestedTo, boolean includePartialValues) {
        LocalDate today=LocalDate.now();
        var all=transactions.findAllWithAssetByPortfolioId(id).stream().sorted(Comparator.comparing(InvestmentTransaction::getDate).thenComparing(InvestmentTransaction::getTime).thenComparing(InvestmentTransaction::getId)).toList();
        LocalDate firstTrade=all.stream()
                .filter(t -> !includePartialValues || t.getType() == TransactionType.BUY || t.getType() == TransactionType.SELL)
                .map(InvestmentTransaction::getDate).filter(d->!d.isAfter(today)).findFirst().orElse(today);
        LocalDate from=requestedFrom==null || (includePartialValues && requestedFrom.isBefore(firstTrade)) ? firstTrade : requestedFrom;
        LocalDate to=requestedTo!=null?requestedTo:today;
        if(from.isAfter(to)||to.isAfter(today)||ChronoUnit.DAYS.between(from,to)>36600) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Selecciona un intervalo válido, sin fechas futuras y de hasta 100 años.");
        Set<String> warnings=new LinkedHashSet<>();
        if (includePartialValues) {
            warnings.add("El valor de las inversiones se estima a partir de las referencias guardadas y del coste de los lotes que conservas.");
            warnings.add("La valoración usa cierres de hasta siete días de antigüedad. Actualiza las referencias desde Cotizaciones.");
            warnings.add("Los dividendos y las ventas cuentan como efectivo cuando los incluyes en el saldo de una cuenta.");
        } else {
            warnings.add("Valor estimado por la evolución de las referencias de mercado desde cada compra, con lotes FIFO. No es el valor liquidativo oficial ni una rentabilidad porcentual.");
            warnings.add("Capital neto = compras menos ventas. El valor estimado excluye efectivo, dividendos cobrados y ventas retiradas; su diferencia no equivale por sí sola a una ganancia.");
            warnings.add("Se utilizan únicamente precios guardados, sin consumir consultas del proveedor. Los huecos indican cantidades o precios insuficientes (máximo siete días desde el cierre disponible). Actualiza las referencias desde Cotizaciones.");
        }
        if(all.stream().anyMatch(t->t.getDate().isAfter(today))) warnings.add("Las operaciones futuras se excluyen hasta su fecha.");
        Map<String,List<State>> groups=new TreeMap<>(); Map<Long,State> states=new HashMap<>();
        Map<String,List<MarketDailyPrice>> cache=new HashMap<>();
        Map<Long, LocalDate> tradedAssets = new HashMap<>();
        Map<String, LocalDate> firstDateByCurrency = new HashMap<>();
        if (includePartialValues) {
            all.stream().filter(t -> !t.getDate().isAfter(to) && (t.getType() == TransactionType.BUY || t.getType() == TransactionType.SELL))
                    .forEach(t -> tradedAssets.putIfAbsent(t.getAsset().getId(), t.getDate()));
        }
        for(var asset:assets.findAllByPortfolioId(id)) {
            if (includePartialValues) {
                LocalDate first = tradedAssets.get(asset.getId());
                if (first == null) continue;
                firstDateByCurrency.merge(asset.getCurrency(), first, (left, right) -> left.isBefore(right) ? left : right);
            }
            State state=new State(asset,reference(asset,cache,warnings)); states.put(asset.getId(),state);
            groups.computeIfAbsent(asset.getCurrency(),ignored->new ArrayList<>()).add(state);
        }
        if(all.isEmpty()) return new PortfolioEvolutionResponse(from,to,List.of(),List.copyOf(warnings));
        Map<String,List<PortfolioEvolutionResponse.Point>> result=new TreeMap<>(); groups.keySet().forEach(c->result.put(c,new ArrayList<>()));
        int next=0;
        for(LocalDate date=from; !date.isAfter(to); date=date.plusDays(1)) {
            while(next<all.size()&&!all.get(next).getDate().isAfter(date)) {
                var trade=all.get(next++); var state=states.get(trade.getAsset().getId()); if(state!=null) state.apply(trade);
            }
            for(var entry:groups.entrySet()) {
                if (includePartialValues && date.isBefore(firstDateByCurrency.get(entry.getKey()))) continue;
                BigDecimal net=ZERO,value=ZERO,dividends=ZERO,fees=ZERO; int missing=0; boolean estimated=false,complete=true;
                for(State state:entry.getValue()) {
                    net=net.add(state.net); dividends=dividends.add(state.dividends); fees=fees.add(state.fees);
                    estimated|=state.estimated; complete&=state.complete;
                    BigDecimal valued=state.value(date); if(valued==null) missing++; else value=value.add(valued);
                }
                BigDecimal marketValue = value;
                if (!includePartialValues) marketValue = missing == 0 ? value.setScale(2,RoundingMode.HALF_UP) : null;
                BigDecimal gainLoss = missing == 0 ? marketValue.subtract(net).add(dividends).subtract(fees) : null;
                result.get(entry.getKey()).add(new PortfolioEvolutionResponse.Point(date,net,marketValue,gainLoss,dividends,fees,missing,estimated,complete));
            }
        }
        return new PortfolioEvolutionResponse(from,to,result.entrySet().stream().map(e->new PortfolioEvolutionResponse.Series(e.getKey(),e.getValue())).toList(),List.copyOf(warnings));
    }
    private NavigableMap<LocalDate,BigDecimal> reference(Asset asset, Map<String,List<MarketDailyPrice>> cache, Set<String> warnings) {
        NavigableMap<LocalDate,BigDecimal> series=new TreeMap<>(); String symbol=asset.getMarketSymbol();
        if(symbol==null||symbol.isBlank()) return series;
        symbol=symbol.trim().toUpperCase(Locale.ROOT);
        var rows=cache.computeIfAbsent(symbol,prices::findBySymbolOrderByPriceDateAsc);
        var meta=metadata.findById(symbol).orElse(null);
        String source=meta==null?null:meta.getCurrency();
        if(source==null) { var distinct=rows.stream().map(MarketDailyPrice::getCurrency).distinct().toList(); if(distinct.size()==1) source=distinct.getFirst(); }
        if(meta!=null&&meta.getHistoryWarning()!=null) warnings.add(asset.getName()+": "+meta.getHistoryWarning());
        if(source==null) return series;
        boolean convert=!source.equals(asset.getCurrency());
        if(convert && !(Set.of("EUR","USD").contains(source)&&Set.of("EUR","USD").contains(asset.getCurrency()))) return series;
        NavigableMap<LocalDate,BigDecimal> fx=new TreeMap<>();
        if(convert) for(var row:cache.computeIfAbsent("EUR/USD",prices::findBySymbolOrderByPriceDateAsc)) if("USD".equals(row.getCurrency())&&row.getClose().signum()>0) fx.put(row.getPriceDate(),row.getClose());
        for(var row:rows) {
            if(!source.equals(row.getCurrency())||row.getClose().signum()<=0||row.getPriceDate().isAfter(LocalDate.now())) continue;
            BigDecimal close=row.getClose();
            if(convert) { BigDecimal rate=close(fx,row.getPriceDate()); if(rate==null) continue; close="USD".equals(source)?close.divide(rate,16,RoundingMode.HALF_UP):close.multiply(rate); }
            series.put(row.getPriceDate(),close);
        }
        return series;
    }
    private static BigDecimal close(NavigableMap<LocalDate,BigDecimal> series,LocalDate date) {
        var row=series.floorEntry(date); return row==null||row.getKey().isBefore(date.minusDays(7))?null:row.getValue();
    }
    private static class Lot {
        BigDecimal quantity; final BigDecimal factor;
        Lot(BigDecimal quantity,BigDecimal factor) { this.quantity=quantity; this.factor=factor; }
    }
    private static class State {
        final NavigableMap<LocalDate,BigDecimal> series; final Deque<Lot> lots=new ArrayDeque<>();
        BigDecimal net=ZERO,dividends=ZERO,fees=ZERO,exposure=ZERO; boolean complete=true,estimated; int missingLots;
        State(Asset asset,NavigableMap<LocalDate,BigDecimal> series) { this.series=series; }
        void apply(InvestmentTransaction trade) {
            estimated|=trade.isTotalAmountEstimated()||trade.isDateIsOrderDate();
            switch(trade.getType()) {
                case DIVIDEND -> dividends=dividends.add(trade.getTotalAmount());
                case FEE -> fees=fees.add(trade.getTotalAmount());
                case BUY -> {
                    net=net.add(trade.getTotalAmount());
                    if(trade.getQuantity()==null) { complete=false; break; }
                    BigDecimal base=close(series,trade.getDate()); BigDecimal factor=null;
                    if(base!=null&&trade.getQuantity().signum()>0) {
                        BigDecimal cost=trade.getUnitPrice()!=null?trade.getUnitPrice():trade.getTotalAmount().divide(trade.getQuantity(),16,RoundingMode.HALF_UP);
                        factor=cost.divide(base,20,RoundingMode.HALF_UP);
                        exposure=exposure.add(trade.getQuantity().multiply(factor));
                    } else missingLots++;
                    lots.add(new Lot(trade.getQuantity(),factor));
                }
                case SELL -> {
                    net=net.subtract(trade.getTotalAmount());
                    if(trade.getQuantity()==null) { complete=false; break; }
                    BigDecimal remaining=trade.getQuantity();
                    while(remaining.signum()>0&&!lots.isEmpty()) {
                        Lot lot=lots.peek(); BigDecimal sold=remaining.min(lot.quantity); lot.quantity=lot.quantity.subtract(sold); remaining=remaining.subtract(sold);
                        if(lot.factor!=null) exposure=exposure.subtract(sold.multiply(lot.factor));
                        if(lot.quantity.signum()==0) { lots.remove(); if(lot.factor==null) missingLots--; }
                    }
                    if(remaining.signum()>0) complete=false;
                }
            }
        }
        BigDecimal value(LocalDate date) {
            if(!complete||missingLots>0) return null;
            if(lots.isEmpty()) return ZERO;
            BigDecimal current=close(series,date); return current==null?null:exposure.multiply(current);
        }
    }
}
