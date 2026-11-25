"use client";

import {useEffect, useState} from "react";
import {LexicalExtensionComposer} from "@lexical/react/LexicalExtensionComposer";
import {RichTextPlugin} from "@lexical/react/LexicalRichTextPlugin";
import {ContentEditable} from "@lexical/react/LexicalContentEditable";
import {HistoryPlugin} from "@lexical/react/LexicalHistoryPlugin";
import {OnChangePlugin} from "@lexical/react/LexicalOnChangePlugin";
import {LexicalErrorBoundary} from "@lexical/react/LexicalErrorBoundary";
import {ListPlugin} from "@lexical/react/LexicalListPlugin";
import {LinkPlugin} from "@lexical/react/LexicalLinkPlugin";
import {useLexicalComposerContext} from "@lexical/react/LexicalComposerContext";
import {HeadingNode, QuoteNode, $createHeadingNode, $createQuoteNode} from "@lexical/rich-text";
import {ListNode, ListItemNode, INSERT_ORDERED_LIST_COMMAND, INSERT_UNORDERED_LIST_COMMAND} from "@lexical/list";
import {LinkNode, $toggleLink} from "@lexical/link";
import {$createParagraphNode, $getRoot, $getSelection, $isRangeSelection, $setSelection, $insertNodes, FORMAT_TEXT_COMMAND, defineExtension} from "lexical";
import {$setBlocksType} from "@lexical/selection";
import {Pilcrow, Heading2, Heading3, Quote, Bold, Italic, List, ListOrdered, Link2} from "lucide-react";
import {TripImageNode, TripImagesContext, $createTripImageNode} from "./TripImageNode";

const nodes = [HeadingNode, QuoteNode, ListNode, ListItemNode, LinkNode, TripImageNode];
const theme = {
  paragraph: "mb-3",
  heading: {h2: "mt-7 text-2xl font-bold", h3: "mt-6 text-xl font-bold"},
  quote: "my-5 border-l-4 border-amber-500 pl-4 italic",
  list: {ul: "my-3 list-disc pl-7", ol: "my-3 list-decimal pl-7"},
  link: "text-amber-700 underline",
  text: {bold: "font-bold", italic: "italic"},
};
const buttonClass = "rounded border border-black bg-white p-2 transition-colors hover:border-border-btn hover:bg-amber-100 focus:border-border-btn focus:outline-none focus:ring-2 focus:ring-border-btn/30";

function Toolbar({images}) {
  const [editor] = useLexicalComposerContext();
  function block(factory) {
    editor.update(() => {
      const selection = $getSelection();
      if ($isRangeSelection(selection)) $setBlocksType(selection, factory);
    });
  }
  function link() {
    const selection = editor.getEditorState().read(() => {
      const current = $getSelection();
      return $isRangeSelection(current) ? current.clone() : null;
    });
    if (!selection) return;
    const url = window.prompt("Link URL (https://...)");
    if (url === null) return;
    if (url && !/^https?:\/\//i.test(url)) {
      window.alert("Use an http or https link.");
      return;
    }
    editor.update(() => {
      $setSelection(selection);
      $toggleLink(url || null);
    });
  }
  function insertImage(event) {
    const id = Number(event.target.value);
    if (!id) return;
    editor.update(() => {
      const nextParagraph = $createParagraphNode();
      $insertNodes([$createTripImageNode(id), nextParagraph]);
      nextParagraph.selectEnd();
    }, {onUpdate: () => editor.focus()});
    event.target.value = "";
  }
  return <div role="toolbar" aria-label="Text formatting" onMouseDown={(event) => {
    if (event.target.closest("button")) event.preventDefault();
  }} className="flex flex-wrap gap-2 border-b border-black p-2">
    <button type="button" className={buttonClass} aria-label="Paragraph" title="Paragraph" onClick={() => block(() => $createParagraphNode())}><Pilcrow size={20} aria-hidden="true" /></button>
    <button type="button" className={buttonClass} aria-label="Heading" title="Heading" onClick={() => block(() => $createHeadingNode("h2"))}><Heading2 size={20} aria-hidden="true" /></button>
    <button type="button" className={buttonClass} aria-label="Subheading" title="Subheading" onClick={() => block(() => $createHeadingNode("h3"))}><Heading3 size={20} aria-hidden="true" /></button>
    <button type="button" className={buttonClass} aria-label="Quote" title="Quote" onClick={() => block(() => $createQuoteNode())}><Quote size={20} aria-hidden="true" /></button>
    <button type="button" className={buttonClass} aria-label="Bold" title="Bold" onClick={() => editor.dispatchCommand(FORMAT_TEXT_COMMAND, "bold")}><Bold size={20} aria-hidden="true" /></button>
    <button type="button" className={buttonClass} aria-label="Italic" title="Italic" onClick={() => editor.dispatchCommand(FORMAT_TEXT_COMMAND, "italic")}><Italic size={20} aria-hidden="true" /></button>
    <button type="button" className={buttonClass} aria-label="Bulleted list" title="Bulleted list" onClick={() => editor.dispatchCommand(INSERT_UNORDERED_LIST_COMMAND, undefined)}><List size={20} aria-hidden="true" /></button>
    <button type="button" className={buttonClass} aria-label="Numbered list" title="Numbered list" onClick={() => editor.dispatchCommand(INSERT_ORDERED_LIST_COMMAND, undefined)}><ListOrdered size={20} aria-hidden="true" /></button>
    <button type="button" className={buttonClass} aria-label="Link" title="Link" onClick={link}><Link2 size={20} aria-hidden="true" /></button>
    <select aria-label="Insert photo" defaultValue="" onChange={insertImage} className={`${buttonClass} w-40 flex-none truncate`}>
      <option value="">Insert photo</option>
      {images.map((image) => <option key={image.id} value={image.id}>{image.caption || `Photo ${image.id}`}</option>)}
    </select>
  </div>;
}

function RemoveMissingImages({images}) {
  const [editor] = useLexicalComposerContext();
  useEffect(() => {
    const allowed = new Set(images.map((image) => image.id));
    editor.update(() => {
      const visit = (node) => {
        for (const child of node.getChildren?.() || []) {
          if (child instanceof TripImageNode && !allowed.has(child.getImageId())) child.remove();
          else visit(child);
        }
      };
      visit($getRoot());
      if ($getRoot().getLastChild() instanceof TripImageNode) {
        $getRoot().append($createParagraphNode());
      }
    });
  }, [editor, images]);
  return null;
}

export default function TripEditor({onChange, initialBody, images = []}) {
  const [extension] = useState(() => defineExtension({name: "TripEditor", namespace: "TripEditor",
    nodes: () => nodes, theme,
    ...(initialBody ? {$initialEditorState: JSON.stringify(initialBody)} : {}),
  }));
  return <TripImagesContext.Provider value={images}><LexicalExtensionComposer extension={extension} contentEditable={null}>
    <div className="rounded-lg border-2 border-black bg-white transition-colors hover:border-border-btn focus-within:border-border-btn focus-within:ring-2 focus-within:ring-border-btn/30">
      <Toolbar images={images} />
      <div className="group relative min-h-48 p-3">
        <RichTextPlugin contentEditable={<ContentEditable aria-label="Trip story" className="min-h-40 text-lg leading-relaxed outline-none" />}
          placeholder={<p className="pointer-events-none absolute left-3 top-3 text-lg leading-relaxed text-gray-500 group-focus-within:hidden">Tell the story of your trip...</p>}
          ErrorBoundary={LexicalErrorBoundary} />
      </div>
      <HistoryPlugin />
      <ListPlugin />
      <LinkPlugin />
      <OnChangePlugin onChange={(state) => onChange(state.toJSON())} />
      <RemoveMissingImages images={images} />
    </div>
  </LexicalExtensionComposer></TripImagesContext.Provider>;
}
