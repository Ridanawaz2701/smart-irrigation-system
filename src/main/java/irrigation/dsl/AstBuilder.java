package irrigation.dsl;

import irrigation.parser.PolicyBaseVisitor;
import irrigation.parser.PolicyParser;
import java.util.ArrayList;
import java.util.List;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.tree.ErrorNode;
import org.antlr.v4.runtime.tree.ParseTree;

/**
 * Walks the ANTLR parse tree (visitor pattern) and builds our own AST.
 *
 * <p>Parse tree = what ANTLR gives us (one node per grammar rule, very detailed).
 * AST = our clean objects ({@link Ast}). Each {@code visitXxx} method below turns
 * one kind of parse-tree node into one kind of AST node, calling {@code visit}
 * recursively on the children.
 *
 * <p>Error recovery, second half: a statement whose subtree contains a syntax error is
 * skipped; a statement that is syntactically fine but semantically invalid (for example
 * {@code IRRIGATE 0}) is skipped with an error message. All other statements survive.
 */
final class AstBuilder extends PolicyBaseVisitor<Object> {

    private final List<String> errors = new ArrayList<>();

    /**
     * Builds the rules from a parse tree.
     *
     * @param tree the parse tree of a whole policy
     * @return the valid rules in file order
     */
    List<Ast.Rule> build(PolicyParser.PolicyContext tree) {
        List<Ast.Rule> rules = new ArrayList<>();
        for (PolicyParser.StatementContext statement : tree.statement()) {
            if (hasSyntaxError(statement)) {
                continue;   // the error listener already reported it
            }
            try {
                rules.add((Ast.Rule) visit(statement));
            } catch (IllegalArgumentException e) {
                errors.add("invalid rule at line " + statement.getStart().getLine() + " - " + e.getMessage());
            }
        }
        return rules;
    }

    /**
     * Returns the semantic errors found while building (not the syntax errors).
     *
     * @return a copy of the messages
     */
    List<String> getErrors() {
        return new ArrayList<>(errors);
    }

    /** True if ANTLR had to repair anything inside this subtree. */
    private static boolean hasSyntaxError(ParseTree node) {
        if (node instanceof ErrorNode) {
            return true;
        }
        if (node instanceof ParserRuleContext ctx && ctx.exception != null) {
            return true;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            if (hasSyntaxError(node.getChild(i))) {
                return true;
            }
        }
        return false;
    }

    // ---------- one visit method per labelled grammar alternative ----------

    @Override
    public Object visitStatement(PolicyParser.StatementContext ctx) {
        Ast.Condition condition = (Ast.Condition) visit(ctx.condition());
        Ast.Action action = (Ast.Action) visit(ctx.command());
        return new Ast.Rule(condition, action, ctx.getStart().getLine());
    }

    @Override
    public Object visitAndCond(PolicyParser.AndCondContext ctx) {
        return new Ast.And((Ast.Condition) visit(ctx.condition(0)), (Ast.Condition) visit(ctx.condition(1)));
    }

    @Override
    public Object visitOrCond(PolicyParser.OrCondContext ctx) {
        return new Ast.Or((Ast.Condition) visit(ctx.condition(0)), (Ast.Condition) visit(ctx.condition(1)));
    }

    @Override
    public Object visitParenCond(PolicyParser.ParenCondContext ctx) {
        return visit(ctx.condition());       // parentheses only matter for the tree shape
    }

    @Override
    public Object visitCompare(PolicyParser.CompareContext ctx) {
        return new Ast.Comparison(
                Ast.Field.fromText(ctx.FIELD().getText()),
                Ast.Op.fromSymbol(ctx.OP().getText()),
                Integer.parseInt(ctx.NUMBER().getText()));   // NumberFormatException is an IllegalArgumentException
    }

    @Override
    public Object visitIrrigateAction(PolicyParser.IrrigateActionContext ctx) {
        return new Ast.Irrigate(Integer.parseInt(ctx.NUMBER().getText()));
    }

    @Override
    public Object visitAlertAction(PolicyParser.AlertActionContext ctx) {
        String quoted = ctx.STRING().getText();
        return new Ast.Alert(quoted.substring(1, quoted.length() - 1));   // remove the quotes
    }
}
