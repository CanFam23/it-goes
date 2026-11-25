import {createContext, useContext} from "react";
import {DecoratorNode, $applyNodeReplacement, $getNodeByKey} from "lexical";
import Image from "next/image";
import {useLexicalComposerContext} from "@lexical/react/LexicalComposerContext";

export const TripImagesContext = createContext([]);

function Preview({imageId, nodeKey}) {
  const [editor] = useLexicalComposerContext();
  const images = useContext(TripImagesContext);
  const image = images.find((item) => item.id === imageId);
  return image ? <figure className="my-4 w-fit max-w-full text-center"><Image src={image.url} width={640} height={400} alt={image.caption || "Trip photo"}
    className="mx-auto max-h-96 rounded-lg object-contain hover:outline-4 hover:outline-border-btn" />{image.caption && <figcaption className="mt-2 text-center">{image.caption}</figcaption>}
    <button type="button" className="mx-auto mt-1 block text-sm underline" onClick={() => editor.update(() => $getNodeByKey(nodeKey)?.remove())}>
      Remove from story
    </button></figure>
    : <span>Photo unavailable</span>;
}

export class TripImageNode extends DecoratorNode {
  __imageId;
  static getType() { return "image"; }
  static clone(node) { return new TripImageNode(node.__imageId, node.__key); }
  static importJSON(json) { return new TripImageNode(json.imageId); }
  constructor(imageId, key) { super(key); this.__imageId = imageId; }
  getImageId() { return this.__imageId; }
  exportJSON() { return {type: "image", version: 1, imageId: this.__imageId}; }
  createDOM() { return document.createElement("div"); }
  updateDOM() { return false; }
  decorate() { return <Preview imageId={this.__imageId} nodeKey={this.__key} />; }
  isInline() { return false; }
}

export function $createTripImageNode(imageId) {
  return $applyNodeReplacement(new TripImageNode(imageId));
}
