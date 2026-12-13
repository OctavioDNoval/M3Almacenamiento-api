package com.example.m3almacenamiento.configuracion.audit;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.hibernate.Session;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.util.function.Supplier;

/**
 * Ejecuta una acción dejando la marca CLAUDE en los registros de auditoría que genere.
 * El trigger logs_origen copia @origen_actual a logs.origen.
 */
@Component
public class MarcaClaude {
    public static final String ORIGEN = "CLAUDE";

    @PersistenceContext
    private EntityManager entityManager;

    @Transactional
    public <T> T ejecutar(Supplier<T> accion) {
        marcar(ORIGEN);
        try {
            T resultado = accion.get();
            // Los triggers corren al escribir: hay que escribir todo antes de sacar la marca
            entityManager.flush();
            return resultado;
        } finally {
            // La variable vive en la conexión, que vuelve al pool: si queda puesta, marca lo que haga otra persona
            marcar(null);
        }
    }

    private void marcar(String origen) {
        entityManager.unwrap(Session.class).doWork(conexion -> {
            try (PreparedStatement sentencia = conexion.prepareStatement("SET @origen_actual = ?")) {
                sentencia.setString(1, origen);
                sentencia.execute();
            }
        });
    }
}
