package Model;

import jakarta.persistence.*;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

@Entity
@Table(name = "endereco")
@Getter
@Setter
@ToString
@NoArgsConstructor
public class Endereco {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_endereco")
    private Long idEndereco;
    @Column(length = 45)
    private String estado;
    @Column(length = 45)
    private String cidade;
    @Column(nullable = false, length = 9)
    private String cep;
    @Column(length = 100)
    private String bairro;
    @Column(length = 100)
    private String logradouro;
    @Column(length = 2)
    private String uf;
    @Column(length = 10)
    private String numero;
    @Column(length = 100)
    private String complemento;
    @Column(name = "empresa_id")
    private Long empresaId;
    @Column(name = "filial_id")
    private Long filialId;

    @Override
    public final boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Endereco other)) {
            return false;
        }
        return idEndereco != null && Objects.equals(idEndereco, other.getIdEndereco());
    }

    @Override
    public final int hashCode() {
        return Endereco.class.hashCode();
    }
}
