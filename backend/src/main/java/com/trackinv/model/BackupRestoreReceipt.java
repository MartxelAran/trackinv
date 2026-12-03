package com.trackinv.model;
import jakarta.persistence.*;
@Entity @Table(name="backup_restore_receipts", uniqueConstraints=@UniqueConstraint(name="uk_backup_owner_digest",columnNames={"owner_id","digest"}))
public class BackupRestoreReceipt {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="owner_id",nullable=false) private AppUser owner;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="portfolio_id",nullable=false) private Portfolio portfolio;
    @Column(nullable=false,length=64) private String digest;
    public void setOwner(AppUser value) { owner=value; }
    public void setPortfolio(Portfolio value) { portfolio=value; }
    public void setDigest(String value) { digest=value; }
    public Portfolio getPortfolio() { return portfolio; }
}
