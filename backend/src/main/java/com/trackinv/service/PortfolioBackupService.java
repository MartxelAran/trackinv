package com.trackinv.service;

import com.trackinv.dto.PortfolioBackup;
import com.trackinv.dto.PortfolioBackup.*;
import com.trackinv.model.*;
import com.trackinv.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import java.math.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class PortfolioBackupService {
    private final PortfolioContext context;
    private final CurrentUserService users;
    private final AppUserRepository accounts;
    private final PortfolioRepository portfolios;
    private final AssetRepository assets;
    private final InvestmentTransactionRepository trades;
    private final RecurringContributionRepository plans;
    private final ContributionCompletionRepository completions;
    private final WatchlistItemRepository watches;
    private final BackupRestoreReceiptRepository receipts;
    private final ObjectMapper mapper;
    public PortfolioBackupService(PortfolioContext context,CurrentUserService users,AppUserRepository accounts,PortfolioRepository portfolios,AssetRepository assets,InvestmentTransactionRepository trades,RecurringContributionRepository plans,ContributionCompletionRepository completions,WatchlistItemRepository watches,BackupRestoreReceiptRepository receipts,ObjectMapper mapper) {
        this.context=context; this.users=users; this.accounts=accounts; this.portfolios=portfolios; this.assets=assets; this.trades=trades; this.plans=plans; this.completions=completions; this.watches=watches; this.receipts=receipts; this.mapper=mapper;
    }
    @Transactional(readOnly=true, isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public PortfolioBackup export() {
        var portfolio=context.portfolio(); Long id=portfolio.getId();
        return new PortfolioBackup("trackinv-portfolio",1,Instant.now(),new Details(portfolio.getName(),portfolio.getDescription(),text(portfolio.getGoalAmount()),portfolio.getGoalDate(),portfolio.getGoalCurrency()),
                assets.findAllByPortfolioId(id).stream().sorted(Comparator.comparing(Asset::getId)).map(a->new AssetData(a.getId(),a.getName(),a.getIdentifier(),a.getAssetType(),a.getPlatform(),a.getCurrency(),a.getMarketSymbol(),text(a.getTargetWeight()))).toList(),
                trades.findAllWithAssetByPortfolioId(id).stream().sorted(Comparator.comparing(InvestmentTransaction::getId)).map(t->new TradeData(t.getId(),t.getAsset().getId(),t.getType(),t.getDate(),t.getTime(),text(t.getQuantity()),text(t.getUnitPrice()),text(t.getFees()),text(t.getTaxes()),text(t.getTotalAmount()),t.isTotalAmountEstimated(),t.isDateIsOrderDate(),t.getImportReference(),t.getNotes())).toList(),
                plans.findByPortfolioIdOrderByIdAsc(id).stream().map(p->new PlanData(p.getId(),p.getName(),text(p.getAmount()),p.getCurrency(),p.getStartDate(),p.getEndDate(),p.isActive(),p.getAsset()==null?null:p.getAsset().getId())).toList(),
                completions.findByPlanPortfolioId(id).stream().map(c->new CompletionData(c.getPlan().getId(),c.getTransaction().getId(),c.getMonth(),c.getDueDate(),text(c.getPlannedAmount()))).toList(),
                watches.findByPortfolioIdOrderByCreatedAtDescIdDesc(id).stream().map(w->new WatchData(w.getId(),w.getName(),w.getSymbol(),w.getCurrency(),w.getNotes())).toList());
    }
    @Transactional(readOnly=true)
    public Preview preview(MultipartFile file) {
        var parsed=parse(file); var doc=parsed.document();
        Long restored=receipts.findByOwnerIdAndDigest(users.require().getId(),parsed.digest()).map(r->r.getPortfolio().getId()).orElse(null);
        List<String> warnings=new ArrayList<>(List.of("Se creará una cartera independiente; no se reemplazan ni mezclan inversiones existentes.","La copia no incluye contraseñas, claves API ni la caché compartida de precios. Después de recuperar, consulta las referencias desde Cotizaciones."));
        if(doc.transactions().stream().anyMatch(t->t.quantity()==null&&(t.type()==TransactionType.BUY||t.type()==TransactionType.SELL))) warnings.add("Incluye operaciones sin unidades: se conservarán como incompletas.");
        if(restored!=null) warnings.add("Este archivo ya fue recuperado. Se abrirá la cartera existente sin duplicar datos.");
        return new Preview(parsed.digest(),doc.portfolio().name(),doc.assets().size(),doc.transactions().size(),doc.contributions().size(),doc.completions().size(),doc.watchlist().size(),restored,warnings);
    }
    @Transactional
    public Restored restore(MultipartFile file,String expectedDigest) {
        var parsed=parse(file);
        require(parsed.digest().equals(expectedDigest),"El archivo ha cambiado. Revisa de nuevo la copia antes de recuperarla.");
        var owner=users.require(); accounts.lockById(owner.getId()).orElseThrow();
        var previous=receipts.findByOwnerIdAndDigest(owner.getId(),parsed.digest()).orElse(null);
        if(previous!=null) return new Restored(previous.getPortfolio().getId(),previous.getPortfolio().getName(),true);
        var doc=parsed.document(); var details=doc.portfolio(); var portfolio=new Portfolio(); portfolio.setOwner(owner);
        String base=details.name().trim(); portfolio.setName(base.substring(0,Math.min(base.length(),85))+" · Recuperada"); portfolio.setDescription(details.description());
        portfolio.setGoalAmount(decimal(details.goalAmount(),16,2,true)); portfolio.setGoalDate(details.goalDate()); portfolio.setGoalCurrency(details.goalCurrency()); portfolios.save(portfolio);
        Map<Long,Asset> assetMap=new HashMap<>();
        for(var row:doc.assets()) {
            var asset=new Asset(); asset.setPortfolio(portfolio); asset.setName(row.name()); asset.setIdentifier(row.identifier()); asset.setAssetType(row.assetType()); asset.setPlatform(row.platform()); asset.setCurrency(row.currency()); asset.setMarketSymbol(row.marketSymbol()); asset.setTargetWeight(decimal(row.targetWeight(),3,2,true));
            assetMap.put(row.key(),assets.save(asset));
        }
        Map<Long,InvestmentTransaction> tradeMap=new HashMap<>();
        for(var row:doc.transactions().stream().sorted(Comparator.comparing(TradeData::key)).toList()) {
            var trade=new InvestmentTransaction(); trade.setAsset(assetMap.get(row.assetKey())); trade.setType(row.type()); trade.setDate(row.date()); trade.setTime(row.time());
            trade.setQuantity(decimal(row.quantity(),12,8,true)); trade.setUnitPrice(decimal(row.unitPrice(),12,8,true)); trade.setFees(decimal(row.fees(),18,2,false)); trade.setTaxes(decimal(row.taxes(),18,2,false)); trade.setTotalAmount(decimal(row.totalAmount(),18,2,false));
            trade.setTotalAmountEstimated(row.totalAmountEstimated()); trade.setDateIsOrderDate(row.dateIsOrderDate()); trade.setNotes(row.notes());
            if(row.importReference()!=null) trade.setImportReference(digest((portfolio.getId()+":"+row.importReference()).getBytes(StandardCharsets.UTF_8)));
            tradeMap.put(row.key(),trades.save(trade));
        }
        Map<Long,RecurringContribution> planMap=new HashMap<>();
        for(var row:doc.contributions()) {
            var plan=new RecurringContribution(); plan.setPortfolio(portfolio); plan.setName(row.name()); plan.setAmount(decimal(row.amount(),16,2,false)); plan.setCurrency(row.currency()); plan.setStartDate(row.startDate()); plan.setEndDate(row.endDate()); plan.setActive(row.active()); if(row.assetKey()!=null) plan.setAsset(assetMap.get(row.assetKey())); planMap.put(row.key(),plans.save(plan));
        }
        for(var row:doc.completions()) {
            var completion=new ContributionCompletion(); completion.setPlan(planMap.get(row.planKey())); completion.setTransaction(tradeMap.get(row.transactionKey())); completion.setMonth(row.month()); completion.setDueDate(row.dueDate()); completion.setPlannedAmount(decimal(row.plannedAmount(),16,2,false)); completions.save(completion);
        }
        for(var row:doc.watchlist()) { var watch=new WatchlistItem(); watch.setPortfolio(portfolio); watch.setName(row.name()); watch.setSymbol(row.symbol()); watch.setCurrency(row.currency()); watch.setNotes(row.notes()); watches.save(watch); }
        var receipt=new BackupRestoreReceipt(); receipt.setOwner(owner); receipt.setPortfolio(portfolio); receipt.setDigest(parsed.digest()); receipts.save(receipt);
        return new Restored(portfolio.getId(),portfolio.getName(),false);
    }
    private record Parsed(PortfolioBackup document,String digest) { }
    private Parsed parse(MultipartFile file) {
        if(file==null||file.isEmpty()) throw bad("Selecciona una copia JSON de Trackinv.");
        if(file.getSize()>10*1024*1024) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,"La copia supera el límite de 10 MB.");
        PortfolioBackup doc; byte[] bytes;
        try { bytes=file.getBytes(); doc=mapper.readValue(bytes,PortfolioBackup.class); }
        catch(Exception exception) { throw bad("El archivo no es una copia JSON válida de Trackinv."); }
        validate(doc); return new Parsed(doc,digest(bytes));
    }
    private void validate(PortfolioBackup doc) {
        require(doc!=null&&"trackinv-portfolio".equals(doc.format())&&doc.version()==1,"Formato o versión de copia no compatible.");
        require(doc.exportedAt()!=null&&doc.portfolio()!=null,"Faltan los datos de la cartera.");
        var detail=doc.portfolio(); string(detail.name(),100,false); string(detail.description(),500,true);
        var goal=decimal(detail.goalAmount(),16,2,true);
        require((goal==null&&detail.goalDate()==null&&detail.goalCurrency()==null)||(goal!=null&&goal.signum()>0&&detail.goalDate()!=null&&currency(detail.goalCurrency())),"Objetivo de cartera no válido.");
        limit(doc.assets(),5000); limit(doc.transactions(),50000); limit(doc.contributions(),1000); limit(doc.completions(),12000); limit(doc.watchlist(),1000);
        Map<Long,AssetData> assetMap=index(doc.assets(),AssetData::key); Map<Long,TradeData> tradeMap=index(doc.transactions(),TradeData::key); Map<Long,PlanData> planMap=index(doc.contributions(),PlanData::key); index(doc.watchlist(),WatchData::key);
        for(var row:doc.assets()) {
            string(row.name(),255,false); string(row.identifier(),100,true); string(row.platform(),255,false); string(row.marketSymbol(),100,true);
            require(row.assetType()!=null&&currency(row.currency()),"Tipo o divisa de activo no válidos.");
            var weight=decimal(row.targetWeight(),3,2,true); require(weight==null||weight.compareTo(new BigDecimal("100"))<=0,"Distribución objetivo no válida.");
        }
        Map<Long,BigDecimal> quantities=new HashMap<>(); Set<Long> incomplete=new HashSet<>(); Set<String> importReferences=new HashSet<>();
        for(var row:doc.transactions().stream().sorted(Comparator.comparing(TradeData::date,Comparator.nullsFirst(Comparator.naturalOrder())).thenComparing(TradeData::time,Comparator.nullsFirst(Comparator.naturalOrder())).thenComparing(TradeData::key)).toList()) {
            require(assetMap.containsKey(row.assetKey())&&row.type()!=null&&row.date()!=null&&row.time()!=null,"Operación sin activo, tipo o fecha válidos.");
            require(row.totalAmountEstimated()!=null&&row.dateIsOrderDate()!=null,"Faltan las marcas de fiabilidad de una operación.");
            require(row.date().getYear()>=1900&&row.date().getYear()<=2200,"Fecha fuera del intervalo admitido.");
            string(row.notes(),100000,true); string(row.importReference(),64,true);
            require(row.importReference()==null||(row.importReference().matches("[a-fA-F0-9]{64}")&&importReferences.add(row.importReference())),"Referencia de importación no válida o duplicada.");
            var quantity=decimal(row.quantity(),12,8,true); var unit=decimal(row.unitPrice(),12,8,true);
            decimal(row.fees(),18,2,false); decimal(row.taxes(),18,2,false); decimal(row.totalAmount(),18,2,false);
            if(row.type()==TransactionType.BUY||row.type()==TransactionType.SELL) {
                require(quantity==null||quantity.signum()>0,"Las unidades deben ser positivas."); require(unit==null||unit.signum()>0,"El precio debe ser positivo.");
                if(row.type()==TransactionType.BUY) { if(quantity==null) incomplete.add(row.assetKey()); else quantities.merge(row.assetKey(),quantity,BigDecimal::add); }
                else { require(quantity!=null&&!incomplete.contains(row.assetKey())&&quantities.getOrDefault(row.assetKey(),BigDecimal.ZERO).compareTo(quantity)>=0,"La copia contiene una venta sin unidades suficientes o con historial incompleto."); quantities.merge(row.assetKey(),quantity.negate(),BigDecimal::add); }
            } else require(quantity==null&&unit==null,"Dividendos y comisiones no admiten unidades ni precio.");
        }
        for(var row:doc.contributions()) {
            require(row.assetKey()==null || assetMap.containsKey(row.assetKey()) && assetMap.get(row.assetKey()).currency().equals(row.currency()),"Activo de aportación no válido.");
            require(row.active()!=null,"Falta el estado de un plan de aportación.");
            string(row.name(),100,false); require(decimal(row.amount(),16,2,false).signum()>0&&currency(row.currency())&&row.startDate()!=null&&(row.endDate()==null||!row.endDate().isBefore(row.startDate())),"Plan de aportaciones no válido.");
        }
        Set<String> months=new HashSet<>(); Set<Long> linked=new HashSet<>();
        for(var row:doc.completions()) {
            var plan=planMap.get(row.planKey()); var trade=tradeMap.get(row.transactionKey());
            require(plan!=null&&trade!=null&&row.month()!=null&&row.dueDate()!=null,"Aportación vinculada a un registro inexistente.");
            require(row.month().getDayOfMonth()==1&&YearMonth.from(row.month()).equals(YearMonth.from(row.dueDate()))&&months.add(row.planKey()+":"+row.month())&&linked.add(row.transactionKey()),"Mes o vínculo de aportación duplicado o no válido.");
            require((plan.assetKey()==null||plan.assetKey().equals(trade.assetKey()))&&trade.type()==TransactionType.BUY&&plan.currency().equals(assetMap.get(trade.assetKey()).currency())&&YearMonth.from(trade.date()).equals(YearMonth.from(row.month()))&&!trade.totalAmountEstimated()&&!trade.dateIsOrderDate(),"La aportación debe vincularse a una compra verificada del mismo mes y divisa.");
            require(!trade.date().isAfter(LocalDate.now())&&!row.dueDate().isBefore(plan.startDate())&&(plan.endDate()==null||!row.dueDate().isAfter(plan.endDate())),"La aportación queda fuera de su periodo o contiene una compra futura.");
            require(decimal(row.plannedAmount(),16,2,false).signum()>0,"Importe de aportación no válido.");
        }
        Set<String> watchKeys=new HashSet<>();
        for(var row:doc.watchlist()) { string(row.name(),255,false); string(row.symbol(),100,false); string(row.notes(),1000,true); require(currency(row.currency())&&row.symbol().equals(row.symbol().trim().toUpperCase(Locale.ROOT))&&watchKeys.add(row.symbol()+":"+row.currency()),"Producto de seguimiento duplicado o no válido."); }
    }
    private static <T> void limit(List<T> rows,int max) { require(rows!=null&&rows.size()<=max&&rows.stream().noneMatch(Objects::isNull),"La copia tiene listas ausentes, registros vacíos o demasiados datos."); }
    private static <T> Map<Long,T> index(List<T> rows,Function<T,Long> key) {
        Map<Long,T> result=new HashMap<>(); for(T row:rows) { Long id=key.apply(row); require(id!=null&&id>0&&result.put(id,row)==null,"Identificador ausente o duplicado en la copia."); } return result;
    }
    private static void string(String value,int max,boolean optional) { require(value==null?optional:value.length()<=max&&value.indexOf('\0')<0&&(optional||!value.isBlank()),"Texto ausente o demasiado largo en la copia."); }
    private static boolean currency(String value) { return value!=null&&value.matches("[A-Z]{3}"); }
    private static BigDecimal decimal(String value,int integer,int scale,boolean optional) {
        if(value==null) { require(optional,"Falta un importe en la copia."); return null; }
        require(value.length()<=64&&value.matches("[0-9]+(\\.[0-9]+)?"),"Formato decimal no válido en la copia.");
        BigDecimal number=new BigDecimal(value); require(number.scale()<=scale&&number.precision()-number.scale()<=integer,"La copia contiene un importe fuera de precisión."); return number;
    }
    private static String text(BigDecimal value) { return value==null?null:value.toPlainString(); }
    private static String digest(byte[] bytes) { try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); } catch(NoSuchAlgorithmException e) { throw new IllegalStateException(e); } }
    private static void require(boolean valid,String message) { if(!valid) throw bad(message); }
    private static ResponseStatusException bad(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST,message); }

    @Transactional(readOnly=true, isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public String csv(String kind) {
        var doc=export(); StringBuilder out=new StringBuilder("\uFEFF");
        if("assets".equals(kind)) {
            line(out,"id","nombre","identificador","tipo","plataforma","divisa","simbolo","peso_objetivo");
            for(var a:doc.assets()) line(out,a.key(),a.name(),a.identifier(),a.assetType(),a.platform(),a.currency(),a.marketSymbol(),a.targetWeight());
        } else if("transactions".equals(kind)) {
            Map<Long,AssetData> lookup=doc.assets().stream().collect(Collectors.toMap(AssetData::key,Function.identity()));
            line(out,"id","activo_id","activo","plataforma","divisa","tipo","fecha","hora","unidades","precio","comisiones","impuestos","neto","estimado","fecha_orden","referencia_importacion","notas");
            for(var t:doc.transactions()) { var a=lookup.get(t.assetKey()); line(out,t.key(),t.assetKey(),a.name(),a.platform(),a.currency(),t.type(),t.date(),t.time(),t.quantity(),t.unitPrice(),t.fees(),t.taxes(),t.totalAmount(),t.totalAmountEstimated(),t.dateIsOrderDate(),t.importReference(),t.notes()); }
        } else throw bad("Selecciona activos u operaciones para exportar.");
        return out.toString();
    }
    private static void line(StringBuilder out,Object... values) {
        for(int i=0;i<values.length;i++) { if(i>0) out.append(';'); String value=values[i]==null?"":values[i].toString(); if(value.matches("(?s)\\s*[=+@-].*")||value.startsWith("\t")||value.startsWith("\r")) value="'"+value; out.append('"').append(value.replace("\"","\"\"")).append('"'); } out.append("\r\n");
    }
}
