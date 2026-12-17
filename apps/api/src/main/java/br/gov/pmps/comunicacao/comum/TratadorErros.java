package br.gov.pmps.comunicacao.comum;

import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Converte falhas em respostas seguras: mensagens previstas seguem ao cliente e detalhes técnicos
 * ficam apenas no log interno, sem conteúdo documental, credenciais ou dados pessoais.
 */
@RestControllerAdvice
public class TratadorErros {

    private static final Logger LOG = LoggerFactory.getLogger(TratadorErros.class);

    @ExceptionHandler(ErroHttp.class)
    public ResponseEntity<Map<String, Object>> erroPrevisto(ErroHttp erro) {
        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("error", erro.getMessage());
        if (erro.getCodigo() != null) {
            corpo.put("code", erro.getCodigo());
        }
        return ResponseEntity.status(erro.getStatus()).body(corpo);
    }

    @ExceptionHandler(FalhaNegocio.class)
    public ResponseEntity<Map<String, Object>> falhaNegocio(FalhaNegocio falha) {
        return ResponseEntity.status(status(falha.getTipo())).body(falha.getCodigo() == null ? Map.<String, Object>of("error", falha.getMessage())
                : Map.<String, Object>of("error", falha.getMessage(), "code", falha.getCodigo()));
    }

    static int status(FalhaNegocio.Tipo tipo) {
        return switch (tipo) {
            case DADOS_INVALIDOS -> 400;
            case NAO_AUTENTICADO -> 401;
            case ACESSO_NEGADO -> 403;
            case NAO_ENCONTRADO -> 404;
            case CONFLITO -> 409;
            case FORMATO_NAO_SUPORTADO -> 415;
        };
    }

    // Restrições do banco (registro duplicado, referência inexistente) são falhas do cliente, não do servidor.
    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<Map<String, Object>> registroDuplicado() {
        return ResponseEntity.status(409).body(Map.of("error", "Já existe um registro com esses dados."));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> integridadeViolada(DataIntegrityViolationException erro) {
        LOG.warn("Restrição de integridade violada: {}", erro.getClass().getSimpleName());
        return ResponseEntity.status(409).body(Map.of("error", "A operação não respeita os cadastros relacionados."));
    }

    @ExceptionHandler(ErroLimiteRequisicoes.class)
    public ResponseEntity<Map<String, Object>> limiteExcedido(ErroLimiteRequisicoes erro) {
        LOG.warn("Limite de requisições excedido");
        return ResponseEntity.status(429)
                .header("Retry-After", String.valueOf(erro.getSegundosParaNovaTentativa()))
                .body(ErroLimiteRequisicoes.corpo());
    }

    // Rotas inexistentes e métodos não publicados respondem igualmente como recurso não encontrado.
    @ExceptionHandler({ NoHandlerFoundException.class, NoResourceFoundException.class, HttpRequestMethodNotSupportedException.class })
    public ResponseEntity<Map<String, Object>> naoEncontrado() {
        return ResponseEntity.status(404).body(Map.of("error", "Recurso não encontrado."));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> corpoIlegivel() {
        return ResponseEntity.status(400).body(Map.of("error", "Requisição inválida."));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<Map<String, Object>> tipoNaoSuportado() {
        return ResponseEntity.status(415).body(Map.of("error", "Formato de conteúdo não permitido."));
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Map<String, Object>> falhaBanco(DataAccessException erro) {
        // A mensagem do PostgreSQL pode conter valores das colunas; registra-se apenas a classe da falha.
        LOG.error("Erro não tratado de acesso ao banco: {}", erro.getClass().getSimpleName());
        return falhaGenerica();
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> erroInesperado(Exception erro) {
        LOG.error("Erro não tratado", erro);
        return falhaGenerica();
    }

    private static ResponseEntity<Map<String, Object>> falhaGenerica() {
        return ResponseEntity.status(500).body(Map.of("error", "Não foi possível concluir a operação."));
    }
}
