package com.casaforno.casa_forno.repositories;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.casaforno.casa_forno.models.Pedido;

public interface PedidoRepository extends JpaRepository<Pedido, Long> {
    @EntityGraph(attributePaths = { "usuario", "detalles", "detalles.producto" })
    List<Pedido> findAllByOrderByFechaDesc();

    @EntityGraph(attributePaths = { "usuario", "detalles", "detalles.producto" })
    List<Pedido> findByUsuarioIdOrderByFechaDesc(Long usuarioId);
}
