-- LGPD (arts. 6º, III e 46): versões antigas gravavam o e-mail de login do Gestor/Barbeiro em
-- agendamento.nota_alteracao, texto que é exibido ao cliente. Remove esses e-mails retroativamente.

-- 1) Formato legado conhecido: "Alterado pelo Gestor (email@x.com): ..." / "No-Show registrado pelo Barbeiro (email@x.com): ..."
UPDATE agendamento
SET nota_alteracao = regexp_replace(
        nota_alteracao,
        '^((Alterado|No-Show registrado) pelo (Gestor|Barbeiro)) \([^)]*@[^)]*\):',
        '\1:')
WHERE nota_alteracao ~ '^(Alterado|No-Show registrado) pelo (Gestor|Barbeiro) \([^)]*@[^)]*\):';

-- 2) Qualquer outro e-mail remanescente digitado em texto livre (motivo/observação)
UPDATE agendamento
SET nota_alteracao = regexp_replace(
        nota_alteracao,
        '[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}',
        '[e-mail removido]',
        'g')
WHERE nota_alteracao ~ '[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}';
