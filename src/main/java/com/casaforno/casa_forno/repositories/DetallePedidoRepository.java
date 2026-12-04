package com.casaforno.casa_forno.repositories;

import org.springframework.data.jpa.repository.JpaRepository;

import com.casaforno.casa_forno.models.DetallePedido;

public interface DetallePedidoRepository extends JpaRepository<DetallePedido, Long> {
}
