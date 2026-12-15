package br.gov.pmps.comunicacao.saude;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import br.gov.pmps.comunicacao.comum.Mapas;
import br.gov.pmps.comunicacao.comum.Tempo;

/** Verificação de disponibilidade usada pelo healthcheck dos contêineres. */
@RestController
public class ControladorSaude {

    @GetMapping("/api/v1/health")
    public Map<String, Object> saude() {
        return Mapas.de("status", "ok", "service", "comunicacao-interna-api", "timestamp", Tempo.iso(Tempo.agora()));
    }
}
