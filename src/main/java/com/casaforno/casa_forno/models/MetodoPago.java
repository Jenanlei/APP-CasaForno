package com.casaforno.casa_forno.models;

public enum MetodoPago {
    // YAPE y PLIN se mantienen para poder leer pedidos históricos.
    YAPE_PLIN, EFECTIVO, YAPE, PLIN
}
