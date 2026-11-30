package com.trackinv.repository;

import com.trackinv.model.MarketSymbolMetadata;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MarketSymbolMetadataRepository extends JpaRepository<MarketSymbolMetadata, String> { }
