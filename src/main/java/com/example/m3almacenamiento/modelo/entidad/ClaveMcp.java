package com.example.m3almacenamiento.modelo.entidad;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.LocalDateTime;

/**
 * Clave personal con la que el Claude de un administrador entra a /mcp.
 * Solo se guarda el hash: la clave en texto plano se muestra una única vez, al generarla.
 */
@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "clave_mcp")
@Builder
public class ClaveMcp {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_clave_mcp")
    private Long idClaveMcp;

    // Una clave por administrador: generar otra reemplaza a la anterior
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario", nullable = false, unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Usuario usuario;

    @Column(name = "hash_clave", nullable = false, unique = true, length = 64)
    private String hashClave;

    @Column(name = "fecha_creacion", nullable = false)
    private LocalDateTime fechaCreacion;

    @Column(name = "ultimo_uso")
    private LocalDateTime ultimoUso;
}
