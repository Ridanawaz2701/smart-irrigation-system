/*
 * Policy.g4 - grammar of the irrigation policy language (our DSL).
 *
 * Example policy:
 *
 *     # comment
 *     IF moisture < 30 THEN IRRIGATE 20;
 *     IF temperature > 40 AND moisture < 50 THEN IRRIGATE 10;
 *     IF temperature >= 46 OR moisture == 0 THEN ALERT "Extreme conditions";
 *
 * Operator precedence: AND binds tighter than OR (AND is listed first).
 * Parentheses can be used to change that.
 */
grammar Policy;

// ---------- parser rules ----------

policy    : statement* EOF ;

statement : IF condition THEN command SEMI ;

condition
    : condition AND condition        # AndCond
    | condition OR condition         # OrCond
    | LPAREN condition RPAREN        # ParenCond
    | FIELD OP NUMBER                # Compare
    ;

command
    : IRRIGATE NUMBER                # IrrigateAction
    | ALERT STRING                   # AlertAction
    ;

// ---------- lexer rules ----------

IF        : 'IF' ;
THEN      : 'THEN' ;
AND       : 'AND' ;
OR        : 'OR' ;
IRRIGATE  : 'IRRIGATE' ;
ALERT     : 'ALERT' ;

FIELD     : 'moisture' | 'temperature' ;
OP        : '<=' | '>=' | '==' | '<' | '>' ;
NUMBER    : [0-9]+ ;
STRING    : '"' ~["\r\n]* '"' ;

SEMI      : ';' ;
LPAREN    : '(' ;
RPAREN    : ')' ;

COMMENT   : '#' ~[\r\n]* -> skip ;
WS        : [ \t\r\n]+ -> skip ;

// Catch-all: any other character becomes a token, so the PARSER reports it as
// a normal syntax error (instead of the lexer silently dropping it).
// This rule MUST stay last.
ERROR_CHAR : . ;
