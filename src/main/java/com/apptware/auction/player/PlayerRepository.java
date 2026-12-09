package com.apptware.auction.player;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlayerRepository extends JpaRepository<Player, Long> {

    Page<Player> findByPlayerNameContainingIgnoreCase(String playerName, Pageable pageable);
}
