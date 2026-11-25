package dev.vitor.barbearia.ProjetoBarber.senha;

/** Publicado quando um link de autoatendimento é criado; o e-mail é enviado somente após o commit. */
public record RedefinicaoSenhaSolicitadaEvent(String email, String nome, String link, long validadeMinutos) {}
