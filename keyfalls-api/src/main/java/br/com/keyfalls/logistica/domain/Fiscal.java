package br.com.keyfalls.logistica.domain;

import br.com.keyfalls.shared.domain.CPF;
import br.com.keyfalls.shared.domain.RegraDeNegocioException;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;

import java.util.Objects;

@Embeddable
public record Fiscal(
    @Column(name = "nome_fiscal", nullable = false, length = 180)
    String nomeCompleto,
    @Embedded
    @AttributeOverride(name = "numero", column = @Column(name = "cpf_fiscal", nullable = false, length = 11))
    CPF cpf
) {

    public Fiscal {
        if (nomeCompleto == null || nomeCompleto.isBlank()) {
            throw new RegraDeNegocioException("Nome completo do fiscal obrigatorio.");
        }
        Objects.requireNonNull(cpf, "CPF do fiscal obrigatorio.");
        nomeCompleto = nomeCompleto.trim();
    }
}
