package com.example.m3almacenamiento.controladores;

import com.example.m3almacenamiento.modelo.DTO.response.ClaveMcpResponse;
import com.example.m3almacenamiento.servicios.ClaveMcpService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** Cada administrador maneja únicamente su propia clave. */
@RestController
@RequestMapping("/mcp-claves")
@RequiredArgsConstructor
public class ClaveMcpController {
    private final ClaveMcpService claveMcpService;

    @GetMapping("/admin/mia")
    public ResponseEntity<ClaveMcpResponse> obtenerEstado(Authentication auth) {
        return ResponseEntity.ok(claveMcpService.obtenerEstado(auth.getName()));
    }

    @PostMapping("/admin/mia")
    public ResponseEntity<ClaveMcpResponse> generar(Authentication auth) {
        return ResponseEntity.ok(claveMcpService.generar(auth.getName()));
    }

    @DeleteMapping("/admin/mia")
    public ResponseEntity<Void> revocar(Authentication auth) {
        claveMcpService.revocar(auth.getName());
        return ResponseEntity.noContent().build();
    }
}
