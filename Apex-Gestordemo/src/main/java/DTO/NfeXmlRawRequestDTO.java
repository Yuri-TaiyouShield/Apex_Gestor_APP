package DTO;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record NfeXmlRawRequestDTO(@NotBlank @Size(max = 5_500_000) String xml) {
}
