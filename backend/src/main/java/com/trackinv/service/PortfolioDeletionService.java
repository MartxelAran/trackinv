package com.trackinv.service;

import com.trackinv.repository.AppUserRepository;
import com.trackinv.repository.AssetRepository;
import com.trackinv.repository.BackupRestoreReceiptRepository;
import com.trackinv.repository.ContributionCompletionRepository;
import com.trackinv.repository.InvestmentTransactionRepository;
import com.trackinv.repository.PortfolioRepository;
import com.trackinv.repository.RecurringContributionRepository;
import com.trackinv.repository.WatchlistItemRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PortfolioDeletionService {
    private final CurrentUserService users;
    private final AppUserRepository accounts;
    private final PortfolioRepository portfolios;
    private final AssetRepository assets;
    private final InvestmentTransactionRepository transactions;
    private final ContributionCompletionRepository completions;
    private final RecurringContributionRepository contributions;
    private final WatchlistItemRepository watchlist;
    private final BackupRestoreReceiptRepository receipts;

    public PortfolioDeletionService(CurrentUserService users, AppUserRepository accounts, PortfolioRepository portfolios,
                                    AssetRepository assets, InvestmentTransactionRepository transactions,
                                    ContributionCompletionRepository completions, RecurringContributionRepository contributions,
                                    WatchlistItemRepository watchlist, BackupRestoreReceiptRepository receipts) {
        this.users = users;
        this.accounts = accounts;
        this.portfolios = portfolios;
        this.assets = assets;
        this.transactions = transactions;
        this.completions = completions;
        this.contributions = contributions;
        this.watchlist = watchlist;
        this.receipts = receipts;
    }

    @Transactional
    public void delete(Long id) {
        Long ownerId = users.require().getId();
        try {
            // Backup restore takes the same account lock before reading its receipt.
            accounts.lockById(ownerId).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.NOT_FOUND, "Cartera no encontrada."));
            portfolios.lockByIdAndOwnerId(id, ownerId).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.NOT_FOUND, "Cartera no encontrada."));

            completions.deleteForPortfolio(id);
            contributions.deleteForPortfolio(id);
            transactions.deleteForPortfolio(id);
            assets.deleteForPortfolio(id);
            watchlist.deleteForPortfolio(id);
            receipts.deleteForPortfolio(id, ownerId);
            portfolios.deleteByIdAndOwnerId(id, ownerId);
        } catch (DataIntegrityViolationException | PessimisticLockingFailureException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No se pudo borrar la cartera. Vuelve a cargarla y reintenta la operación.");
        }
    }
}
